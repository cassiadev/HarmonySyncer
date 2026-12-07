package com.cassiadev.harmonysyncer.audio

import com.cassiadev.harmonysyncer.tests.TakeLoopSuite
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TakeLoopTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun `drops frames before the first frame in buffer and draft`() =
        TakeLoopSuite.dropsFramesBeforeTheFirstFrameInBufferAndDraft()

    @Test fun `drops everything until the first frame is decided`() =
        TakeLoopSuite.dropsEverythingUntilTheFirstFrameIsDecided()

    @Test fun `stop before the first frame keeps nothing`() =
        TakeLoopSuite.stopBeforeTheFirstFrameKeepsNothing()

    @Test fun `elapsed time and limit count kept frames`() =
        TakeLoopSuite.elapsedTimeAndLimitCountKeptFrames()

    @Test fun `reports input frames after each read`() =
        TakeLoopSuite.reportsInputFramesAfterEachRead()

    @Test fun `interruption before the first frame returns an empty take`() =
        TakeLoopSuite.interruptionBeforeTheFirstFrameReturnsAnEmptyTake()

    @Test fun `stops when asked and keeps every frame in the draft`() =
        TakeLoopSuite.stopsWhenAskedAndKeepsEveryFrameInTheDraft()

    @Test fun `stopping keeps what the microphone already captured`() =
        TakeLoopSuite.stoppingKeepsWhatTheMicrophoneAlreadyCaptured()

    @Test fun `the captured tail stops at the time limit`() =
        TakeLoopSuite.capturedTailStopsAtTheTimeLimit()

    @Test fun `stops at the time limit`() = TakeLoopSuite.stopsAtTheTimeLimit()
    @Test fun `silencing interrupts and keeps frames`() = TakeLoopSuite.silencingInterruptsAndKeepsFrames()
    @Test fun `read error before any frame is reported as unavailable`() =
        TakeLoopSuite.readErrorBeforeAnyFrameIsReportedAsUnavailable()

    @Test fun `silencing stays reported after it is lifted`() =
        TakeLoopSuite.silencingStaysReportedAfterItIsLifted()

    @Test fun `silencing before any frame is reported as unavailable`() =
        TakeLoopSuite.silencingBeforeAnyFrameIsReportedAsUnavailable()

    @Test fun `a stop before the first frame of a silenced take is still reported as unavailable`() =
        TakeLoopSuite.stopBeforeTheFirstFrameOfASilencedTakeIsStillReportedAsUnavailable()

    @Test fun `read error after frames keeps them`() = TakeLoopSuite.readErrorAfterFramesKeepsThem()
    @Test fun `keeps recording when the draft fails`() = TakeLoopSuite.keepsRecordingWhenTheDraftFails()
    @Test fun `reports elapsed milliseconds`() = TakeLoopSuite.reportsElapsedMilliseconds()

    /** Verifies readTake against Android's real file-backed RecordingDrafts claim/delete lifecycle. */
    @Test
    fun `file backed draft persists recorded frames and releases path on zero frame failure`() {
        val drafts = RecordingDrafts(folder.root)
        val okDraft = checkNotNull(drafts.create("ok", 8_000))
        var next: Short = 0
        var calls = 0
        val take = readTake(
            sampleRate = 8_000,
            maxFrames = 100,
            chunkFrames = 10,
            read = { buf, off, cnt -> repeat(cnt) { buf[off + it] = next++ }; cnt },
            readAvailable = { _, _, _ -> 0 },
            shouldStop = { ++calls >= 3 },
            isInterrupted = { false },
            draft = okDraft,
            onProgress = {},
        )
        assertArrayEquals(take.clip.samples, checkNotNull(okDraft.loadClip()).samples)
        okDraft.delete()
        okDraft.release()

        val failingDraft = checkNotNull(drafts.create("fail", 8_000))
        assertThrows(IllegalStateException::class.java) {
            readTake(
                sampleRate = 8_000,
                maxFrames = 100,
                chunkFrames = 10,
                read = { _, _, _ -> -3 },
                readAvailable = { _, _, _ -> 0 },
                shouldStop = { false },
                isInterrupted = { false },
                draft = failingDraft,
                onProgress = {},
            )
        }
        val file = File(folder.root, "fail@8000.pcm")
        assertFalse(file.exists())
        file.writeBytes(byteArrayOf(1, 0))
        assertEquals(1, drafts.claimLeftovers().size)
    }
}
