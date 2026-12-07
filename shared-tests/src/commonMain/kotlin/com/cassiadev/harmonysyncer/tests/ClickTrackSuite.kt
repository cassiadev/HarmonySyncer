package com.cassiadev.harmonysyncer.tests

import com.cassiadev.harmonysyncer.audio.ClickCursor
import com.cassiadev.harmonysyncer.audio.ClickGridSettle
import com.cassiadev.harmonysyncer.audio.chooseFirstClickFrame
import com.cassiadev.harmonysyncer.audio.renderClickChunk
import com.cassiadev.harmonysyncer.audio.shouldMoveClickFrame
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

object ClickTrackSuite {
    private const val RATE = 48_000
    private const val CLICK_FRAMES = RATE / 50

    val tests: List<NamedTest> = listOf(
        NamedTest("clicksStartExactlyOnTheirFrames", ::clicksStartExactlyOnTheirFrames),
        NamedTest("chunkedRenderingEqualsOnePass", ::chunkedRenderingEqualsOnePass),
        NamedTest("mutedChunksAreSilentButKeepTheBeatCount", ::mutedChunksAreSilentButKeepTheBeatCount),
        NamedTest("earlierFirstFrameSkipsBeatsAlreadyPassed", ::earlierFirstFrameSkipsBeatsAlreadyPassed),
        NamedTest("overlappingClicksKeepBothWaveforms", ::overlappingClicksKeepBothWaveforms),
        NamedTest("laterFirstFrameNeverRepeatsABeat", ::laterFirstFrameNeverRepeatsABeat),
        NamedTest("firstClickFrameComesAfterWrittenFrames", ::firstClickFrameComesAfterWrittenFrames),
        NamedTest("clickFrameMovesOnlyPastTwoMilliseconds", ::clickFrameMovesOnlyPastTwoMilliseconds),
        NamedTest("smallDifferenceKeepsTheGridAndPlays", ::smallDifferenceKeepsTheGridAndPlays),
        NamedTest("jumpGoesQuietUntilTwoReadingsAgree", ::jumpGoesQuietUntilTwoReadingsAgree),
        NamedTest("routeChangeGoesQuietUntilTwoReadingsAgree", ::routeChangeGoesQuietUntilTwoReadingsAgree),
        NamedTest("clicksComeBackAfterASecondEvenIfReadingsNeverAgree", ::clicksComeBackAfterASecondEvenIfReadingsNeverAgree),
        NamedTest("clicksComeBackAfterASecondWithoutAnyReading", ::clicksComeBackAfterASecondWithoutAnyReading),
    )

    private fun render(
        from: Long,
        until: Long,
        firstClickFrame: Long,
        cursor: ClickCursor,
        chunk: Int = (until - from).toInt(),
        muted: Boolean = false,
    ): ShortArray {
        val result = ShortArray((until - from).toInt())
        var frame = from
        while (frame < until) {
            val size = minOf(chunk.toLong(), until - frame).toInt()
            val out = ShortArray(size)
            renderClickChunk(out, frame, firstClickFrame, 120, 4, RATE, muted, cursor)
            out.copyInto(result, (frame - from).toInt())
            frame += size
        }
        return result
    }

    private fun zeroCrossings(samples: ShortArray, from: Int, count: Int): Int =
        (from + 1 until from + count).count { (samples[it - 1] < 0) != (samples[it] < 0) }

    private fun firstNonZero(samples: ShortArray, from: Int = 0): Int =
        (from until samples.size).first { samples[it] != 0.toShort() }

    fun clicksStartExactlyOnTheirFrames() {
        val out = render(0, 96_000, 1_000, ClickCursor())

        assertEquals(0.toShort(), out[1_000])
        assertEquals(1_001, firstNonZero(out))
        assertEquals(25_001, firstNonZero(out, 1_000 + CLICK_FRAMES))
        val accent = zeroCrossings(out, 1_000, CLICK_FRAMES)
        val normal = zeroCrossings(out, 25_000, CLICK_FRAMES)
        assertTrue(accent in (normal * 18 / 10)..(normal * 22 / 10), "accent $accent normal $normal")
    }

    fun chunkedRenderingEqualsOnePass() {
        val whole = render(0, 96_000, 1_000, ClickCursor())
        for (chunk in listOf(7, 480, 1_000)) {
            assertContentEquals(whole, render(0, 96_000, 1_000, ClickCursor(), chunk), "chunk $chunk")
        }
    }

    fun mutedChunksAreSilentButKeepTheBeatCount() {
        val cursor = ClickCursor()
        val muted = render(0, 26_000, 1_000, cursor, muted = true)
        val open = render(26_000, 60_000, 1_000, cursor)

        assertTrue(muted.all { it == 0.toShort() })
        // Beat 2 starts at 1 000 + 48 000.
        assertEquals(49_001 - 26_000, firstNonZero(open))
    }

    fun earlierFirstFrameSkipsBeatsAlreadyPassed() {
        val cursor = ClickCursor()
        render(0, 12_000, 1_000, cursor)
        // Beat 1 now falls at −5 000, already written; beat 2 at 19 000 is the next to sound, beat 3 at 43 000 is later.
        val after = render(12_000, 40_000, 1_000 - 30_000, cursor)

        assertEquals(19_001 - 12_000, firstNonZero(after))
        assertEquals(3L, cursor.nextBeat)
    }

    fun overlappingClicksKeepBothWaveforms() {
        // Beat 0 starts at 1 000; after a 2.5 ms chunk the first frame moves so beat 1 starts 5 ms after beat 0.
        val moved = 1_240L - 24_000
        val split = ClickCursor()
        render(0, 1_120, 1_000, split)
        val chunked = render(1_120, 1_500, moved, split) + render(1_500, 4_000, moved, split)
        val whole = ClickCursor()
        render(0, 1_120, 1_000, whole)
        val onePass = render(1_120, 4_000, moved, whole)

        val accent = render(0, CLICK_FRAMES.toLong(), 0, ClickCursor())
        val regular = render(24_000, 24_000L + CLICK_FRAMES, 0, ClickCursor())
        val expected = ShortArray(4_000 - 1_120) { index ->
            val frame = 1_120 + index
            val sum = accent.getOrElse(frame - 1_000) { 0 } + regular.getOrElse(frame - 1_240) { 0 }
            sum.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        assertContentEquals(expected, chunked)
        assertContentEquals(expected, onePass)
    }

    fun laterFirstFrameNeverRepeatsABeat() {
        val cursor = ClickCursor()
        val before = render(0, 1_240, 1_000, cursor)
        val after = render(1_240, 48_000, 13_000, cursor)
        val uninterrupted = render(0, 48_000, 1_000, ClickCursor())

        // Beat 0 finishes from where it started.
        assertContentEquals(uninterrupted.copyOfRange(0, 1_000 + CLICK_FRAMES), (before + after).copyOfRange(0, 1_000 + CLICK_FRAMES))
        // Beat 0 does not sound again at the moved position; beat 1 does, at 13 000 + 24 000.
        assertTrue(after.copyOfRange(13_000 - 1_240, 13_000 - 1_240 + CLICK_FRAMES).all { it == 0.toShort() })
        assertEquals(37_001 - 1_240, firstNonZero(after, 1_000 + CLICK_FRAMES - 1_240))
    }

    fun firstClickFrameComesAfterWrittenFrames() {
        assertEquals(48_480L, chooseFirstClickFrame(48_000, 480, 40_000))
        assertEquals(7_200L, chooseFirstClickFrame(0, 480, 7_200))
    }

    fun clickFrameMovesOnlyPastTwoMilliseconds() {
        assertFalse(shouldMoveClickFrame(10_000, 10_096, 48_000))
        assertTrue(shouldMoveClickFrame(10_000, 10_097, 48_000))
        assertTrue(shouldMoveClickFrame(10_000, 9_903, 48_000))
    }

    fun smallDifferenceKeepsTheGridAndPlays() {
        val settle = ClickGridSettle()

        assertEquals(10_000L, settle.onMeasured(current = 10_000, measured = 10_050, sampleRate = RATE, nowNanos = 0))
        assertFalse(settle.settling)
    }

    fun jumpGoesQuietUntilTwoReadingsAgree() {
        // Steps like those logged on the M33 after plugging in earphones: −34, −30, −112 ms, then steady.
        val settle = ClickGridSettle()
        var frame = settle.onMeasured(10_000, 10_000 - 1_622, RATE, 0)
        assertTrue(settle.settling)
        frame = settle.onMeasured(frame, frame - 1_457, RATE, 0)
        assertTrue(settle.settling)
        frame = settle.onMeasured(frame, frame - 5_384, RATE, 0)
        assertTrue(settle.settling)

        assertEquals(frame - 7, settle.onMeasured(frame, frame - 7, RATE, 0))
        assertFalse(settle.settling)
    }

    fun routeChangeGoesQuietUntilTwoReadingsAgree() {
        val settle = ClickGridSettle()
        settle.startSettling(nowNanos = 0)
        assertTrue(settle.settling)

        // The first reading after the change has nothing to agree with yet.
        assertEquals(10_010L, settle.onMeasured(10_000, 10_010, RATE, 0))
        assertTrue(settle.settling)
        assertEquals(10_020L, settle.onMeasured(10_010, 10_020, RATE, 0))
        assertFalse(settle.settling)
    }

    fun clicksComeBackAfterASecondEvenIfReadingsNeverAgree() {
        val settle = ClickGridSettle()
        settle.startSettling(nowNanos = 0)
        settle.onMeasured(10_000, 11_000, RATE, nowNanos = 500_000_000)
        settle.endIfTooLong(nowNanos = 500_000_000)
        assertTrue(settle.settling)

        settle.onMeasured(11_000, 12_000, RATE, nowNanos = 900_000_000)
        settle.endIfTooLong(nowNanos = 1_000_000_000)
        assertFalse(settle.settling)
    }

    fun clicksComeBackAfterASecondWithoutAnyReading() {
        // No timestamp at all, or one that stopped moving: the player never calls onMeasured.
        val settle = ClickGridSettle()
        settle.startSettling(nowNanos = 0)

        settle.endIfTooLong(nowNanos = 999_999_999)
        assertTrue(settle.settling)
        settle.endIfTooLong(nowNanos = 1_000_000_000)
        assertFalse(settle.settling)
    }
}
