package com.cassiadev.harmonysyncer.tests

import com.cassiadev.harmonysyncer.audio.MICROPHONE_UNAVAILABLE_MESSAGE
import com.cassiadev.harmonysyncer.audio.TakeDraft
import com.cassiadev.harmonysyncer.audio.TakeInterruptionLatch
import com.cassiadev.harmonysyncer.audio.TakeStopReason
import com.cassiadev.harmonysyncer.audio.readTake
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class InMemoryTakeDraft(
    override val displayName: String,
    initiallyIntact: Boolean = true,
) : TakeDraft {
    private val stored = mutableListOf<Short>()
    private var closed = false
    override var isIntact: Boolean = initiallyIntact
        private set
    var deleted: Boolean = false
        private set
    var released: Boolean = false
        private set

    fun readStoredSamples(): ShortArray = stored.toShortArray()

    override fun append(samples: ShortArray, offset: Int, count: Int): Boolean {
        if (!isIntact || closed) {
            isIntact = false
            return false
        }
        for (index in 0 until count) stored += samples[offset + index]
        return true
    }

    override fun close() {
        closed = true
    }

    override fun delete() {
        close()
        deleted = true
    }

    override fun release() {
        close()
        released = true
    }
}

object TakeLoopSuite {
    val tests: List<NamedTest> = listOf(
        NamedTest("dropsFramesBeforeTheFirstFrameInBufferAndDraft", ::dropsFramesBeforeTheFirstFrameInBufferAndDraft),
        NamedTest("dropsEverythingUntilTheFirstFrameIsDecided", ::dropsEverythingUntilTheFirstFrameIsDecided),
        NamedTest("stopBeforeTheFirstFrameKeepsNothing", ::stopBeforeTheFirstFrameKeepsNothing),
        NamedTest("elapsedTimeAndLimitCountKeptFrames", ::elapsedTimeAndLimitCountKeptFrames),
        NamedTest("reportsInputFramesAfterEachRead", ::reportsInputFramesAfterEachRead),
        NamedTest("interruptionBeforeTheFirstFrameReturnsAnEmptyTake", ::interruptionBeforeTheFirstFrameReturnsAnEmptyTake),
        NamedTest("stopsWhenAskedAndKeepsEveryFrameInTheDraft", ::stopsWhenAskedAndKeepsEveryFrameInTheDraft),
        NamedTest("stoppingKeepsWhatTheMicrophoneAlreadyCaptured", ::stoppingKeepsWhatTheMicrophoneAlreadyCaptured),
        NamedTest("capturedTailStopsAtTheTimeLimit", ::capturedTailStopsAtTheTimeLimit),
        NamedTest("stopsAtTheTimeLimit", ::stopsAtTheTimeLimit),
        NamedTest("silencingInterruptsAndKeepsFrames", ::silencingInterruptsAndKeepsFrames),
        NamedTest("readErrorBeforeAnyFrameIsReportedAsUnavailable", ::readErrorBeforeAnyFrameIsReportedAsUnavailable),
        NamedTest("silencingStaysReportedAfterItIsLifted", ::silencingStaysReportedAfterItIsLifted),
        NamedTest("silencingBeforeAnyFrameIsReportedAsUnavailable", ::silencingBeforeAnyFrameIsReportedAsUnavailable),
        NamedTest("stopBeforeTheFirstFrameOfASilencedTakeIsStillReportedAsUnavailable", ::stopBeforeTheFirstFrameOfASilencedTakeIsStillReportedAsUnavailable),
        NamedTest("readErrorAfterFramesKeepsThem", ::readErrorAfterFramesKeepsThem),
        NamedTest("keepsRecordingWhenTheDraftFails", ::keepsRecordingWhenTheDraftFails),
        NamedTest("reportsElapsedMilliseconds", ::reportsElapsedMilliseconds),
    )

    private class FakeMicrophone(
        private val failAt: Int = -1,
        private val error: Int = -3,
        private var available: Int = 0,
    ) {
        val counts = mutableListOf<Int>()
        private var next: Short = 0

        fun readAvailable(buffer: ShortArray, offset: Int, count: Int): Int {
            val frames = minOf(available, count)
            for (index in 0 until frames) buffer[offset + index] = next++
            available -= frames
            return frames
        }

        fun read(buffer: ShortArray, offset: Int, count: Int): Int {
            if (counts.size == failAt) return error
            counts += count
            for (index in 0 until count) buffer[offset + index] = next++
            return count
        }
    }

    private fun stopOnCall(call: Int): () -> Boolean {
        var calls = 0
        return { ++calls >= call }
    }

    private fun readWith(
        microphone: FakeMicrophone,
        shouldStop: () -> Boolean = { false },
        isInterrupted: () -> Boolean = { false },
        draft: TakeDraft? = null,
        sampleRate: Int = 8_000,
        maxFrames: Int = 1_000,
        chunkFrames: Int = 10,
        onProgress: (Long) -> Unit = {},
        firstFrame: () -> Long? = { 0L },
        onRead: (Long) -> Unit = {},
    ) = readTake(
        sampleRate,
        maxFrames,
        chunkFrames,
        microphone::read,
        microphone::readAvailable,
        shouldStop,
        isInterrupted,
        draft,
        onProgress,
        firstFrame = firstFrame,
        onRead = onRead,
    )

    private fun frames(range: LongRange) = ShortArray(range.count()) { (range.first + it).toShort() }

    fun dropsFramesBeforeTheFirstFrameInBufferAndDraft() {
        val draft = InMemoryTakeDraft("take.wav")

        val take = readWith(FakeMicrophone(), shouldStop = stopOnCall(7), draft = draft, firstFrame = { 25L })

        assertContentEquals(frames(25L..59L), take.clip.samples)
        assertContentEquals(take.clip.samples, draft.readStoredSamples())
    }

    fun dropsEverythingUntilTheFirstFrameIsDecided() {
        var reads = 0
        val take = readWith(
            FakeMicrophone(),
            shouldStop = stopOnCall(7),
            onRead = { reads++ },
            firstFrame = { if (reads <= 3) null else 40L },
        )

        assertContentEquals(frames(40L..59L), take.clip.samples)
    }

    fun stopBeforeTheFirstFrameKeepsNothing() {
        val take = readWith(FakeMicrophone(), shouldStop = stopOnCall(4), firstFrame = { null })

        assertEquals(0, take.clip.samples.size)
        assertEquals(TakeStopReason.Requested, take.stopReason)
    }

    fun elapsedTimeAndLimitCountKeptFrames() {
        val progress = mutableListOf<Long>()

        val take = readWith(FakeMicrophone(), maxFrames = 50, firstFrame = { 100L }, onProgress = { progress += it })

        assertContentEquals(frames(100L..149L), take.clip.samples)
        assertEquals(TakeStopReason.TimeLimit, take.stopReason)
        assertEquals(50L * 1_000 / 8_000, progress.last())
    }

    fun reportsInputFramesAfterEachRead() {
        val inputs = mutableListOf<Long>()

        readWith(FakeMicrophone(), shouldStop = stopOnCall(4), onRead = { inputs += it })

        assertEquals(listOf(10L, 20L, 30L), inputs)
    }

    fun interruptionBeforeTheFirstFrameReturnsAnEmptyTake() {
        val microphone = FakeMicrophone()
        val silencedTake = readWith(microphone, isInterrupted = { microphone.counts.size >= 3 }, firstFrame = { null })
        assertEquals(0, silencedTake.clip.samples.size)
        assertEquals(TakeStopReason.Interrupted, silencedTake.stopReason)

        val failing = readWith(FakeMicrophone(failAt = 3), firstFrame = { null })
        assertEquals(0, failing.clip.samples.size)
        assertEquals(TakeStopReason.Interrupted, failing.stopReason)
    }

    fun stopsWhenAskedAndKeepsEveryFrameInTheDraft() {
        val draft = InMemoryTakeDraft("take.wav")

        val take = readWith(FakeMicrophone(), shouldStop = stopOnCall(3), draft = draft)

        assertEquals(TakeStopReason.Requested, take.stopReason)
        assertContentEquals(ShortArray(20) { it.toShort() }, take.clip.samples)
        assertEquals(8_000, take.clip.sampleRate)
        assertContentEquals(take.clip.samples, draft.readStoredSamples())
    }

    fun stoppingKeepsWhatTheMicrophoneAlreadyCaptured() {
        val draft = InMemoryTakeDraft("take.wav")

        val take = readWith(FakeMicrophone(available = 30), shouldStop = stopOnCall(3), draft = draft)

        assertEquals(TakeStopReason.Requested, take.stopReason)
        assertContentEquals(ShortArray(50) { it.toShort() }, take.clip.samples)
        assertContentEquals(take.clip.samples, draft.readStoredSamples())
    }

    fun capturedTailStopsAtTheTimeLimit() {
        val take = readWith(FakeMicrophone(available = 30), shouldStop = stopOnCall(2), maxFrames = 25)

        assertEquals(25, take.clip.samples.size)
    }

    fun stopsAtTheTimeLimit() {
        val microphone = FakeMicrophone()

        val take = readWith(microphone, maxFrames = 25)

        assertEquals(TakeStopReason.TimeLimit, take.stopReason)
        assertEquals(25, take.clip.samples.size)
        assertEquals(listOf(10, 10, 5), microphone.counts)
    }

    fun silencingInterruptsAndKeepsFrames() {
        val take = readWith(FakeMicrophone(), isInterrupted = stopOnCall(2))

        assertEquals(TakeStopReason.Interrupted, take.stopReason)
        assertEquals(10, take.clip.samples.size)
    }

    fun readErrorBeforeAnyFrameIsReportedAsUnavailable() {
        val draft = InMemoryTakeDraft("take.wav")

        val failure = assertFailsWith<IllegalStateException> {
            readWith(FakeMicrophone(failAt = 0), draft = draft)
        }

        assertEquals(MICROPHONE_UNAVAILABLE_MESSAGE, failure.message)
        assertTrue(draft.deleted)
        assertTrue(draft.released)
    }

    fun silencingStaysReportedAfterItIsLifted() {
        val latch = TakeInterruptionLatch()
        assertFalse(latch.wasInterrupted)

        latch.report(interrupted = true)
        latch.report(interrupted = false)

        assertTrue(latch.wasInterrupted)
    }

    fun silencingBeforeAnyFrameIsReportedAsUnavailable() {
        val draft = InMemoryTakeDraft("take.wav")

        val failure = assertFailsWith<IllegalStateException> {
            readWith(FakeMicrophone(), isInterrupted = { true }, draft = draft)
        }

        assertEquals(MICROPHONE_UNAVAILABLE_MESSAGE, failure.message)
        assertTrue(draft.deleted)
        assertTrue(draft.released)
    }

    fun stopBeforeTheFirstFrameOfASilencedTakeIsStillReportedAsUnavailable() {
        val draft = InMemoryTakeDraft("take.wav")

        val failure = assertFailsWith<IllegalStateException> {
            readWith(FakeMicrophone(available = 4), shouldStop = { true }, isInterrupted = { true }, draft = draft)
        }

        assertEquals(MICROPHONE_UNAVAILABLE_MESSAGE, failure.message)
        assertTrue(draft.deleted)
        assertTrue(draft.released)
    }

    fun readErrorAfterFramesKeepsThem() {
        val take = readWith(FakeMicrophone(failAt = 1))

        assertEquals(TakeStopReason.Interrupted, take.stopReason)
        assertEquals(10, take.clip.samples.size)
    }

    fun keepsRecordingWhenTheDraftFails() {
        val draft = InMemoryTakeDraft("take.wav")
        draft.close()

        val take = readWith(FakeMicrophone(), shouldStop = stopOnCall(3), draft = draft)

        assertEquals(20, take.clip.samples.size)
        assertFalse(draft.isIntact)
    }

    fun reportsElapsedMilliseconds() {
        val reported = mutableListOf<Long>()

        readWith(FakeMicrophone(), shouldStop = stopOnCall(7), sampleRate = 1_000, chunkFrames = 50) { reported += it }

        assertEquals(50L, reported.first())
        assertTrue(reported.containsAll(listOf(100L, 200L, 300L)), reported.toString())
        assertEquals(reported.sorted(), reported)
        assertEquals(300L, reported.last())
    }
}
