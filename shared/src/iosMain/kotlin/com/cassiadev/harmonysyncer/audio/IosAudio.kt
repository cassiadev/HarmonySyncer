package com.cassiadev.harmonysyncer.audio

import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.experimental.ExperimentalObjCRefinement
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.native.HiddenFromObjC
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import kotlinx.cinterop.set
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioEngineConfigurationChangeNotification
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPlayerNode
import platform.AVFAudio.AVAudioPlayerNodeCompletionDataConsumed
import platform.AVFAudio.AVAudioPlayerNodeCompletionDataPlayedBack
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionAllowBluetoothA2DP
import platform.AVFAudio.AVAudioSessionCategoryOptionDefaultToSpeaker
import platform.AVFAudio.AVAudioSessionCategoryPlayAndRecord
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.AVAudioSessionInterruptionTypeBegan
import platform.AVFAudio.AVAudioSessionInterruptionTypeKey
import platform.AVFAudio.AVAudioSessionMediaServicesWereLostNotification
import platform.AVFAudio.AVAudioSessionPortBluetoothHFP
import platform.AVFAudio.AVAudioSessionPortBluetoothLE
import platform.AVFAudio.AVAudioSessionPortBuiltInMic
import platform.AVFAudio.AVAudioSessionPortDescription
import platform.AVFAudio.AVAudioSessionPortHeadphones
import platform.AVFAudio.AVAudioSessionRecordPermissionGranted
import platform.AVFAudio.AVAudioSessionRouteChangeNotification
import platform.AVFAudio.AVAudioSessionRouteChangeReasonKey
import platform.AVFAudio.AVAudioSessionRouteChangeReasonOldDeviceUnavailable
import platform.AVFAudio.AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation
import platform.AVFAudio.AVAudioTime
import platform.AVFAudio.availableInputs
import platform.AVFAudio.currentRoute
import platform.AVFAudio.isInputAvailable
import platform.AVFAudio.setActive
import platform.Foundation.NSNotification
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSOperationQueue
import platform.darwin.NSObjectProtocol
import platform.posix.usleep

private const val NANOS_PER_SECOND = 1_000_000_000L
private const val PLAYBACK_CHUNK_FRAMES = 32_768
private const val PLAYBACK_CHUNKS_IN_FLIGHT = 3
private const val CLICK_LOOKAHEAD_NANOS = 80_000_000L
private const val CLICK_MINIMUM_LEAD_NANOS = 5_000_000L
private const val CAPTURE_CLOCK_GAP_NANOS = 25_000_000L
private const val CAPTURE_STALL_NANOS = 2_000_000_000L
private const val PREVIEW_ERROR = "미리 듣기를 재생할 수 없습니다. 다시 시도해 주세요."
private const val CLICK_ERROR = "이 기기에서 클릭음을 재생할 수 없습니다."

/** Graph and audio session operations run on the main queue. The input callback only fills [CaptureRing]. */
@OptIn(ExperimentalForeignApi::class, ExperimentalAtomicApi::class)
internal class IosAudio(private val loadStandaloneMetronome: () -> MetronomeSettings) {
    private val session = AVAudioSession.sharedInstance()
    private val notifications = NSNotificationCenter.defaultCenter
    private var preview: Preview? = null
    private var capture: Capture? = null
    private var clicks: Clicks? = null
    private var closed = false
    private val observers = listOf(
        observe(AVAudioSessionInterruptionNotification) {
            if (it.number(AVAudioSessionInterruptionTypeKey) == AVAudioSessionInterruptionTypeBegan) interrupt()
        },
        observe(AVAudioSessionRouteChangeNotification) { routeChanged(it) },
        observe(AVAudioSessionMediaServicesWereLostNotification) { interrupt() },
    )

    suspend fun play(clip: PcmClip) {
        check(clip.samples.isNotEmpty()) { PREVIEW_ERROR }
        val format = monoFormat(clip.sampleRate)
        var owned: Preview? = null
        try {
            val current = withContext(Dispatchers.Main.immediate) {
                check(!closed && capture == null) { PREVIEW_ERROR }
                stopPlayback()
                clicks?.let(::stopClicks)
                activate(recording = false, PREVIEW_ERROR)
                val output = Output(AVAudioEngine(), format)
                val playing = Preview(output, CompletableDeferred(), Channel(Channel.UNLIMITED))
                preview = playing
                owned = playing
                playing.observer = observeGraph(output.engine) {
                    if (preview === playing) stopPlayback()
                }
                output.start(PREVIEW_ERROR)
                playing
            }
            var offset = 0
            var inFlight = 0
            while (offset < clip.samples.size && !current.finished.isCompleted) {
                if (inFlight >= PLAYBACK_CHUNKS_IN_FLIGHT) {
                    if (current.bufferDone.receiveCatching().isFailure) break
                    inFlight--
                }
                if (current.finished.isCompleted) break
                val count = minOf(clip.samples.size - offset, PLAYBACK_CHUNK_FRAMES)
                val buffer = withContext(Dispatchers.Default) {
                    makeBuffer(format, clip.samples, offset, count, PREVIEW_ERROR)
                }
                val isLast = offset + count == clip.samples.size
                val scheduled = withContext(Dispatchers.Main.immediate) {
                    if (preview !== current || current.finished.isCompleted) return@withContext false
                    val player = current.output.player
                    if (!current.output.engine.isRunning() || (offset > 0 && !player.isPlaying())) {
                        stopPlayback()
                        return@withContext false
                    }
                    if (isLast) {
                        player.scheduleBuffer(buffer, completionCallbackType = AVAudioPlayerNodeCompletionDataPlayedBack) {
                            // The callback may execute on the render thread. Stop the graph on the caller's queue.
                            current.finished.complete(Unit)
                        }
                    } else {
                        player.scheduleBuffer(buffer, completionCallbackType = AVAudioPlayerNodeCompletionDataConsumed) {
                            current.bufferDone.trySend(Unit)
                        }
                    }
                    if (offset == 0) player.play()
                    true
                }
                if (!scheduled) break
                inFlight++
                offset += count
            }
            current.finished.await()
        } finally {
            withContext(NonCancellable + Dispatchers.Main.immediate) {
                if (owned != null && preview === owned) stopPlayback()
                else if (owned == null) deactivateIfIdle()
            }
        }
    }

    /** Called on the main queue by the preview session. */
    fun stopPlayback() {
        val current = preview ?: return
        preview = null
        current.observer?.let(notifications::removeObserver)
        current.output.stop()
        current.bufferDone.close()
        current.finished.complete(Unit)
        deactivateIfIdle()
    }

    /** Called on the main queue. The recording worker drains its ring before returning the partial take. */
    fun close() {
        if (closed) return
        closed = true
        interrupt()
        observers.forEach(notifications::removeObserver)
    }

    suspend fun record(
        openDraft: (Int) -> TakeDraft?,
        shouldStop: () -> Boolean,
        onProgress: (Long) -> Unit,
        anchor: TakeAnchor?,
    ): RecordedTake {
        var owned: Capture? = null
        try {
            val ring = withContext(Dispatchers.Main.immediate) { startCapture().also { owned = it }.ring }
            val rate = ring.sampleRate
            return withContext(Dispatchers.IO) {
                val firstReadDeadline = monotonicTimeNanos() + NANOS_PER_SECOND
                readTake(
                    sampleRate = rate,
                    maxFrames = AUDIO_MAX_DURATION_SECONDS * rate,
                    chunkFrames = rate / 50,
                    read = ring::read,
                    readAvailable = ring::readAvailable,
                    shouldStop = { !ring.interrupted.load() && shouldStop() },
                    isInterrupted = { ring.interrupted.load() && ring.isEmpty },
                    draft = openDraft(rate),
                    onProgress = onProgress,
                    firstFrame = if (anchor == null) ({ 0L }) else ({ anchor.firstFrame }),
                    onRead = {
                        if (anchor != null && !anchor.stamp.isCompleted) {
                            val stamp = ring.measuredStamp.load()
                                ?: ring.fallbackStamp.load()?.takeIf { monotonicTimeNanos() >= firstReadDeadline }
                            if (stamp != null) anchor.stamp.complete(stamp)
                        }
                    },
                )
            }
        } finally {
            withContext(NonCancellable + Dispatchers.Main.immediate) { owned?.let(::stopCapture) }
        }
    }

    private suspend fun startCapture(): Capture {
        check(!closed && capture == null) { MICROPHONE_UNAVAILABLE_MESSAGE }
        check(session.recordPermission == AVAudioSessionRecordPermissionGranted) { MICROPHONE_DENIED_MESSAGE }
        stopPlayback()
        clicks?.let(::stopClicks)
        activate(recording = true, MICROPHONE_UNAVAILABLE_MESSAGE)
        try {
            check(session.isInputAvailable()) { MICROPHONE_UNAVAILABLE_MESSAGE }
            val preferredMic = session.availableInputs().orEmpty().mapNotNull { it as? AVAudioSessionPortDescription }
                .firstOrNull { it.portType() == AVAudioSessionPortBuiltInMic }
            if (preferredMic != null) {
                check(session.setPreferredInput(preferredMic, error = null)) { MICROPHONE_UNAVAILABLE_MESSAGE }
                val deadline = monotonicTimeNanos() + 500_000_000L
                while (inputPort()?.UID() != preferredMic.UID()) {
                    check(!closed && monotonicTimeNanos() < deadline) { MICROPHONE_UNAVAILABLE_MESSAGE }
                    delay(10)
                }
            }
            val engine = AVAudioEngine()
            val input = engine.inputNode
            val inputFormat = input.outputFormatForBus(0u)
            val rate = inputFormat.sampleRate.roundToInt()
            check(rate in 50..PCM_MAX_SAMPLE_RATE && inputFormat.channelCount > 0u) { MICROPHONE_UNAVAILABLE_MESSAGE }
            val output = Output(engine, monoFormat(rate))
            val ring = CaptureRing(rate)
            val current = Capture(output, ring, inputPort()?.UID())
            capture = current
            input.installTapOnBus(0u, bufferSize = 1_024u, format = null) { buffer, time ->
                if (buffer != null) ring.offer(buffer, time)
            }
            current.tapInstalled = true
            current.observer = observeGraph(engine) {
                if (capture === current) interruptCapture(current)
            }
            output.start(MICROPHONE_UNAVAILABLE_MESSAGE)
            return current
        } catch (failure: Exception) {
            capture?.let(::stopCapture)
            deactivateIfIdle()
            throw failure
        }
    }

    private fun stopCapture(current: Capture) {
        if (capture !== current) return
        capture = null
        current.observer?.let(notifications::removeObserver)
        clicks?.takeIf { it.output === current.output }?.let(::stopClicks)
        if (current.tapInstalled) current.output.engine.inputNode.removeTapOnBus(0u)
        current.output.stop()
        deactivateIfIdle()
    }

    /** Schedules the first beat on the same host clock as the input tap, even if recording clicks are muted. */
    suspend fun playClicks(
        settings: MetronomeSettings,
        recording: Boolean,
        isArmed: () -> Boolean,
        shouldStop: () -> Boolean,
        onCountInStart: (Long) -> Unit,
    ) {
        while (!isArmed()) {
            if (shouldStop()) return
            delay(5)
        }
        if (shouldStop()) return
        var owned: Clicks? = null
        try {
            val (current, initialSettings) = withContext(Dispatchers.Main.immediate) {
                if (shouldStop()) return@withContext null
                // A tempo change can reach the main queue before this graph exists.
                val currentSettings = if (recording) settings else loadStandaloneMetronome()
                startClicks(recording).also { owned = it } to currentSettings
            } ?: return
            val rate = current.output.format.sampleRate.roundToInt()
            val accent = makeClick(current.output.format, rate, accent = true)
            val regular = makeClick(current.output.format, rate, accent = false)
            if (shouldStop()) return
            check(!current.finished.load()) { CLICK_ERROR }
            var playingSettings = initialSettings
            var start = monotonicTimeNanos() + COUNT_IN_LEAD_NANOS
            var beat = 0L
            onCountInStart(start)
            while (!shouldStop()) {
                check(!current.finished.load()) { CLICK_ERROR }
                currentCoroutineContext().ensureActive()
                val now = monotonicTimeNanos()
                current.pendingRestart.exchange(null)?.let { changed ->
                    val restart = withContext(Dispatchers.Main.immediate) {
                        if (shouldStop()) return@withContext false
                        check(clicks === current && !current.finished.load()) { CLICK_ERROR }
                        current.output.player.stop()
                        true
                    }
                    if (!restart) return
                    playingSettings = changed
                    start = monotonicTimeNanos() + COUNT_IN_LEAD_NANOS
                    beat = 0
                    onCountInStart(start)
                }
                val time = start + clickFrameAt(beat, playingSettings.bpm, rate) * NANOS_PER_SECOND / rate
                if (time - now > CLICK_LOOKAHEAD_NANOS) {
                    delay(((time - now - CLICK_LOOKAHEAD_NANOS) / 1_000_000L).coerceIn(1, 20))
                    continue
                }
                val stillPlaying = withContext(Dispatchers.Main.immediate) {
                    if (shouldStop()) return@withContext false
                    check(clicks === current && !current.finished.load()) { CLICK_ERROR }
                    if (!recording && (current.needsRestart.exchange(false) || !current.output.engine.isRunning())) {
                        current.output.player.stop()
                        current.output.start(CLICK_ERROR)
                    }
                    check(current.output.engine.isRunning()) { CLICK_ERROR }
                    if (current.pendingRestart.load() == null && (!recording || canRouteRecordedClicks()) &&
                        time - monotonicTimeNanos() >= CLICK_MINIMUM_LEAD_NANOS
                    ) {
                        val player = current.output.player
                        val buffer = if (beat % playingSettings.beatsPerBar == 0L) accent else regular
                        val whenToPlay = AVAudioTime(hostTime = AVAudioTime.hostTimeForSeconds(time.toDouble() / NANOS_PER_SECOND))
                        if (player.isPlaying()) player.scheduleBuffer(buffer, whenToPlay, 0u, null)
                        else {
                            player.scheduleBuffer(buffer, completionHandler = null)
                            player.playAtTime(whenToPlay)
                        }
                    }
                    true
                }
                if (!stillPlaying) return
                beat++
            }
        } finally {
            withContext(NonCancellable + Dispatchers.Main.immediate) { owned?.let(::stopClicks) }
        }
    }

    /** Called on the main queue by the standalone metronome. */
    fun restartClicks(settings: MetronomeSettings) {
        clicks?.pendingRestart?.store(settings)
    }

    private fun startClicks(recording: Boolean): Clicks {
        check(!closed) { CLICK_ERROR }
        clicks?.let(::stopClicks)
        val output = if (recording) {
            checkNotNull(capture?.output) { CLICK_ERROR }
        } else {
            check(capture == null) { CLICK_ERROR }
            stopPlayback()
            activate(recording = false, CLICK_ERROR)
            Output(AVAudioEngine(), monoFormat(48_000))
        }
        val current = Clicks(output, recording)
        clicks = current
        try {
            if (!recording) {
                current.observer = observeGraph(output.engine) {
                    if (clicks === current && !closed) {
                        current.output.player.stop()
                        current.needsRestart.store(true)
                    }
                }
                output.start(CLICK_ERROR)
            }
            return current
        } catch (failure: Exception) {
            stopClicks(current)
            throw failure
        }
    }

    private fun stopClicks(current: Clicks) {
        if (clicks !== current) return
        clicks = null
        current.finished.store(true)
        current.observer?.let(notifications::removeObserver)
        if (current.recording) current.output.player.stop() else current.output.stop()
        deactivateIfIdle()
    }

    private fun inputPort(): AVAudioSessionPortDescription? =
        session.currentRoute().inputs().firstOrNull() as? AVAudioSessionPortDescription

    private fun canRouteRecordedClicks(): Boolean {
        val outputs = session.currentRoute().outputs()
        // A2DP and USB routes can also be loudspeakers. Send recording clicks only to identified headphones.
        return outputs.isNotEmpty() && outputs.all { output ->
            when ((output as? AVAudioSessionPortDescription)?.portType()) {
                AVAudioSessionPortHeadphones, AVAudioSessionPortBluetoothHFP, AVAudioSessionPortBluetoothLE -> true
                else -> false
            }
        }
    }

    private fun routeChanged(note: NSNotification) {
        val current = capture
        if (current != null) {
            if (!canRouteRecordedClicks()) current.output.player.stop()
            if (!current.output.engine.isRunning() || current.inputUid != inputPort()?.UID()) interruptCapture(current)
        } else if (note.number(AVAudioSessionRouteChangeReasonKey) == AVAudioSessionRouteChangeReasonOldDeviceUnavailable) {
            stopPlayback()
        }
    }

    private fun interrupt() {
        capture?.let(::interruptCapture)
        stopPlayback()
        clicks?.let(::stopClicks)
    }

    private fun interruptCapture(current: Capture) {
        current.ring.interrupted.store(true)
        current.output.player.stop()
    }

    private fun activate(recording: Boolean, message: String) {
        val changed = if (recording) {
            session.setCategory(
                AVAudioSessionCategoryPlayAndRecord,
                withOptions = AVAudioSessionCategoryOptionDefaultToSpeaker or AVAudioSessionCategoryOptionAllowBluetoothA2DP,
                error = null,
            )
        } else {
            session.setCategory(AVAudioSessionCategoryPlayback, error = null)
        }
        check(changed && session.setActive(true, error = null)) { message }
    }

    private fun deactivateIfIdle() {
        if (capture == null && preview == null && clicks == null) {
            session.setActive(false, withOptions = AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation, error = null)
        }
    }

    private fun observe(name: String?, action: (NSNotification) -> Unit): NSObjectProtocol =
        notifications.addObserverForName(name, `object` = null, queue = NSOperationQueue.mainQueue) { it?.let(action) }

    private fun observeGraph(engine: AVAudioEngine, action: () -> Unit): NSObjectProtocol =
        notifications.addObserverForName(
            AVAudioEngineConfigurationChangeNotification, `object` = engine, queue = NSOperationQueue.mainQueue,
        ) { action() }

    private class Output(val engine: AVAudioEngine, val format: AVAudioFormat) {
        val player = AVAudioPlayerNode()

        init {
            engine.attachNode(player)
            engine.connect(player, to = engine.mainMixerNode, format = format)
        }

        fun start(message: String) {
            engine.prepare()
            check(engine.startAndReturnError(null)) { message }
        }

        fun stop() {
            player.stop()
            engine.stop()
        }
    }

    private class Preview(
        val output: Output,
        val finished: CompletableDeferred<Unit>,
        val bufferDone: Channel<Unit>,
    ) {
        var observer: NSObjectProtocol? = null
    }

    private class Capture(val output: Output, val ring: CaptureRing, val inputUid: String?) {
        var observer: NSObjectProtocol? = null
        var tapInstalled = false
    }

    private class Clicks(val output: Output, val recording: Boolean) {
        var observer: NSObjectProtocol? = null
        val finished = AtomicBoolean(false)
        val needsRestart = AtomicBoolean(false)
        val pendingRestart = AtomicReference<MetronomeSettings?>(null)
    }
}

/** One producer (the tap) and one consumer (the recording worker). Full rings end the take instead of dropping time. */
@OptIn(ExperimentalForeignApi::class, ExperimentalAtomicApi::class, ExperimentalObjCRefinement::class)
@HiddenFromObjC
class CaptureRing(val sampleRate: Int) {
    private val samples = ShortArray(sampleRate)
    private val readFrame = AtomicInt(0)
    private val writeFrame = AtomicInt(0)
    // The tap is the only reader and writer of the native sample and host clocks.
    private var nextSampleTime: Long? = null
    private var nextHostNanos: Long? = null
    private var lastRead = monotonicTimeNanos()
    val interrupted = AtomicBoolean(false)
    val measuredStamp = AtomicReference<CaptureStamp?>(null)
    val fallbackStamp = AtomicReference<CaptureStamp?>(null)
    val isEmpty: Boolean get() = readFrame.load() == writeFrame.load()

    fun offer(buffer: AVAudioPCMBuffer, time: AVAudioTime?) {
        if (interrupted.load()) return
        val count = buffer.frameLength.toInt()
        if (count == 0) return
        val first = writeFrame.load()
        val channels = buffer.format.channelCount.toInt()
        if (channels < 1 || count > samples.size - (first - readFrame.load()) ||
            buffer.format.sampleRate.roundToInt() != sampleRate
        ) {
            interrupted.store(true)
            return
        }
        val sampleTime = if (time?.sampleTimeValid == true) time.sampleTime else null
        val expectedSample = nextSampleTime
        if (sampleTime != null && expectedSample != null && sampleTime != expectedSample) {
            interrupted.store(true)
            return
        }
        val hostNanos = if (time?.hostTimeValid == true) {
            (AVAudioTime.secondsForHostTime(time.hostTime) * NANOS_PER_SECOND).toLong()
        } else {
            null
        }
        val expectedHost = nextHostNanos
        if (hostNanos != null && expectedHost != null && abs(hostNanos - expectedHost) > CAPTURE_CLOCK_GAP_NANOS) {
            interrupted.store(true)
            return
        }
        val floats = buffer.floatChannelData
        val shorts = buffer.int16ChannelData
        if (floats == null && shorts == null) {
            interrupted.store(true)
            return
        }
        val stride = buffer.stride.toInt()
        val interleaved = buffer.format.interleaved
        var destination = first % samples.size
        for (frame in 0 until count) {
            var sum = 0.0
            for (channel in 0 until channels) {
                val plane = if (interleaved) 0 else channel
                val offset = frame * stride + if (interleaved) channel else 0
                val sample = if (floats != null) {
                    floats[plane]?.get(offset)?.let { it * 32768.0 } ?: 0.0
                } else {
                    shorts!![plane]?.get(offset)?.toDouble() ?: 0.0
                }
                if (sample.isFinite()) sum += sample
            }
            samples[destination] = (sum / channels).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            destination++
            if (destination == samples.size) destination = 0
        }
        if (interrupted.load()) return
        if (hostNanos != null && measuredStamp.load() == null) {
            measuredStamp.store(CaptureStamp(sampleRate, FrameTime(first.toLong(), hostNanos), measured = true))
        } else if (fallbackStamp.load() == null) {
            fallbackStamp.store(CaptureStamp(sampleRate, FrameTime(first.toLong() + count, monotonicTimeNanos()), measured = false))
        }
        val durationNanos = count.toLong() * NANOS_PER_SECOND / sampleRate
        // Advance both clocks with the frames published to the worker; keep projecting past an untimed buffer.
        nextSampleTime = sampleTime?.plus(count) ?: expectedSample?.plus(count)
        nextHostNanos = hostNanos?.plus(durationNanos) ?: expectedHost?.plus(durationNanos)
        writeFrame.store(first + count)
    }

    fun read(buffer: ShortArray, offset: Int, count: Int): Int {
        val deadline = monotonicTimeNanos() + 50_000_000L
        while (true) {
            val read = readAvailable(buffer, offset, count)
            val now = monotonicTimeNanos()
            if (read > 0) {
                lastRead = now
                return read
            }
            if (now - lastRead >= CAPTURE_STALL_NANOS) interrupted.store(true)
            if (interrupted.load() || now >= deadline) return 0
            usleep(2_000u)
        }
    }

    fun readAvailable(buffer: ShortArray, offset: Int, count: Int): Int {
        val first = readFrame.load()
        val available = minOf(count, writeFrame.load() - first)
        if (available == 0) return 0
        val start = first % samples.size
        val tail = minOf(available, samples.size - start)
        samples.copyInto(buffer, offset, start, start + tail)
        if (tail < available) samples.copyInto(buffer, offset + tail, 0, available - tail)
        readFrame.store(first + available)
        return available
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun monoFormat(sampleRate: Int): AVAudioFormat =
    AVAudioFormat(standardFormatWithSampleRate = sampleRate.toDouble(), channels = 1u)

@OptIn(ExperimentalForeignApi::class)
private suspend fun makeBuffer(
    format: AVAudioFormat,
    samples: ShortArray,
    offset: Int = 0,
    count: Int = samples.size - offset,
    errorMessage: String = PREVIEW_ERROR,
): AVAudioPCMBuffer {
    val buffer = AVAudioPCMBuffer(format, frameCapacity = count.toUInt())
    val data = checkNotNull(buffer.floatChannelData?.get(0)) { errorMessage }
    val context = currentCoroutineContext()
    for (frame in 0 until count) {
        if (frame % 2_048 == 0) context.ensureActive()
        data[frame] = samples[offset + frame] / 32768f
    }
    buffer.frameLength = count.toUInt()
    return buffer
}

@OptIn(ExperimentalForeignApi::class)
private suspend fun makeClick(format: AVAudioFormat, rate: Int, accent: Boolean): AVAudioPCMBuffer {
    val bpm = 120
    val start = if (accent) 0 else clickFrameAt(1, bpm, rate)
    val samples = ShortArray(rate / 50)
    renderClickChunk(samples, start, 0, bpm, 4, rate, muted = false, ClickCursor())
    return makeBuffer(format, samples, errorMessage = CLICK_ERROR)
}

private fun NSNotification.number(key: String?): ULong? = (userInfo?.get(key) as? NSNumber)?.unsignedLongLongValue
