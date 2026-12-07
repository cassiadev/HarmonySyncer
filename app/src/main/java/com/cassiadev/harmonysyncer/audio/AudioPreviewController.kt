package com.cassiadev.harmonysyncer.audio

import android.content.Context
import android.net.Uri
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

typealias AudioPreviewController = AudioPreviewSession<Uri>

private val RECORDING_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")

internal fun formatFileTimestamp(time: LocalDateTime = LocalDateTime.now()): String = time.format(RECORDING_TIME_FORMAT)

fun AudioPreviewController(context: Context): AudioPreviewController {
    val app = context.applicationContext
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val loader = AudioFileLoader(app.contentResolver)
    val player = PcmPreviewPlayer()
    val assets = app.assets
    val recorder = TakeRecorder(app)
    val store = RecordingStore(app.contentResolver)
    val drafts = RecordingDrafts(File(app.filesDir, "recordings-in-progress"))
    val clicks = ClickTrackPlayer()
    val metronomeStore = MetronomeSettingsStore(app)
    return AudioPreviewSession(
        scope = scope,
        ioDispatcher = Dispatchers.IO,
        renderDispatcher = Dispatchers.Default,
        loadFile = loader::load,
        render = { a, b, settings ->
            val context = currentCoroutineContext()
            preparePreview(a, b, settings, checkActive = { context.ensureActive() })
        },
        playPreview = player::play,
        stopPlayback = player::stop,
        closePlayback = player::close,
        loadSamplePair = { BundledVocalDemo.loadSamplePair(assets::open) },
        normalize = { a, b ->
            val context = currentCoroutineContext()
            normalizePreviewRates(a, b, checkActive = { context.ensureActive() })
        },
        recordTake = { baseName, shouldStop, onProgress, anchor ->
            recorder.record({ rate -> drafts.create(baseName, rate) }, shouldStop, onProgress, anchor)
        },
        saveRecording = { name, wav -> store.save(name, wav) },
        recoverRecordings = { saveLeftoverDrafts(drafts) { name, wav -> store.save(name, wav) } },
        loadMetronome = metronomeStore::load,
        saveMetronome = metronomeStore::save,
        playClicks = { settings, recording, isArmed, shouldStop, onCountInStart ->
            clicks.play(settings, recording, isArmed, shouldStop) { nanos, _ -> onCountInStart(nanos) }
        },
        restartClicks = clicks::restart,
        fileTimestamp = { formatFileTimestamp() },
    )
}
