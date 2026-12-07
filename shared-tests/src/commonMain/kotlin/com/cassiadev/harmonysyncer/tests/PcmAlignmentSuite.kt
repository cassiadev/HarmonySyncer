package com.cassiadev.harmonysyncer.tests

import com.cassiadev.harmonysyncer.audio.alignFromOnsets
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame

object PcmAlignmentSuite {
    val tests: List<NamedTest> = listOf(
        NamedTest("alignsTracksWhoseOnsetsDifferBy20Milliseconds", ::alignsTracksWhoseOnsetsDifferBy20Milliseconds),
        NamedTest("reportsNegativeOffsetWhenBStartsBeforeA", ::reportsNegativeOffsetWhenBStartsBeforeA),
        NamedTest("trimsEqualOnsetsAndReturnsZeroOffset", ::trimsEqualOnsetsAndReturnsZeroOffset),
        NamedTest("padsAWithSilenceWhenItsRemainingSamplesEndFirst", ::padsAWithSilenceWhenItsRemainingSamplesEndFirst),
        NamedTest("padsBBasedOnRemainingLengthEvenWhenItsOriginalTrackIsLonger", ::padsBBasedOnRemainingLengthEvenWhenItsOriginalTrackIsLonger),
        NamedTest("acceptsOnsetsAtTheLastSample", ::acceptsOnsetsAtTheLastSample),
        NamedTest("preservesFractionalMillisecondsAtOtherSampleRates", ::preservesFractionalMillisecondsAtOtherSampleRates),
        NamedTest("doesNotModifyOrShareStorageWithInputArrays", ::doesNotModifyOrShareStorageWithInputArrays),
        NamedTest("rejectsNegativeAndOutOfBoundsOnsetA", ::rejectsNegativeAndOutOfBoundsOnsetA),
        NamedTest("rejectsNegativeAndOutOfBoundsOnsetB", ::rejectsNegativeAndOutOfBoundsOnsetB),
        NamedTest("rejectsEmptyTracksBecauseTheyCannotHaveAnOnset", ::rejectsEmptyTracksBecauseTheyCannotHaveAnOnset),
        NamedTest("rejectsZeroAndNegativeSampleRates", ::rejectsZeroAndNegativeSampleRates),
    )

    fun alignsTracksWhoseOnsetsDifferBy20Milliseconds() {
        val trackA = ShortArray(4_800).apply {
            this[480] = 20_000
            this[481] = 10_000
        }
        val trackB = ShortArray(4_800).apply {
            this[1_440] = 20_000
            this[1_441] = 10_000
        }

        val result = alignFromOnsets(trackA, 480, trackB, 1_440, 48_000)

        assertEquals(960, result.originalOffsetFrames)
        assertDoubleEquals(20.0, result.originalOffsetMs, 0.001)
        assertEquals(4_320, result.trackA.size)
        assertEquals(4_320, result.trackB.size)
        assertEquals(20_000, result.trackA[0].toInt())
        assertEquals(20_000, result.trackB[0].toInt())
        assertEquals(10_000, result.trackA[1].toInt())
        assertEquals(10_000, result.trackB[1].toInt())
    }

    fun reportsNegativeOffsetWhenBStartsBeforeA() {
        val result = alignFromOnsets(
            trackA = shortArrayOf(0, 0, 0, 1_000, -1_000),
            onsetA = 3,
            trackB = shortArrayOf(0, 2_000, -2_000),
            onsetB = 1,
            sampleRate = 1_000,
        )

        assertEquals(-2, result.originalOffsetFrames)
        assertDoubleEquals(-2.0, result.originalOffsetMs, 0.001)
        assertContentEquals(shortArrayOf(1_000, -1_000), result.trackA)
        assertContentEquals(shortArrayOf(2_000, -2_000), result.trackB)
    }

    fun trimsEqualOnsetsAndReturnsZeroOffset() {
        val result = alignFromOnsets(
            trackA = shortArrayOf(7, 1_000, -1_000),
            onsetA = 1,
            trackB = shortArrayOf(-7, 2_000, -2_000),
            onsetB = 1,
            sampleRate = 48_000,
        )

        assertEquals(0, result.originalOffsetFrames)
        assertDoubleEquals(0.0, result.originalOffsetMs, 0.0)
        assertContentEquals(shortArrayOf(1_000, -1_000), result.trackA)
        assertContentEquals(shortArrayOf(2_000, -2_000), result.trackB)
    }

    fun padsAWithSilenceWhenItsRemainingSamplesEndFirst() {
        val result = alignFromOnsets(
            trackA = shortArrayOf(0, 1_000),
            onsetA = 1,
            trackB = shortArrayOf(0, 0, 2_000, 3_000, 4_000),
            onsetB = 2,
            sampleRate = 48_000,
        )

        assertContentEquals(shortArrayOf(1_000, 0, 0), result.trackA)
        assertContentEquals(shortArrayOf(2_000, 3_000, 4_000), result.trackB)
    }

    fun padsBBasedOnRemainingLengthEvenWhenItsOriginalTrackIsLonger() {
        val result = alignFromOnsets(
            trackA = shortArrayOf(1_000, 2_000, 3_000),
            onsetA = 0,
            trackB = shortArrayOf(0, 0, 0, 4_000),
            onsetB = 3,
            sampleRate = 48_000,
        )

        assertContentEquals(shortArrayOf(1_000, 2_000, 3_000), result.trackA)
        assertContentEquals(shortArrayOf(4_000, 0, 0), result.trackB)
    }

    fun acceptsOnsetsAtTheLastSample() {
        val result = alignFromOnsets(shortArrayOf(0, 4), 1, shortArrayOf(0, 0, 8), 2, 48_000)

        assertContentEquals(shortArrayOf(4), result.trackA)
        assertContentEquals(shortArrayOf(8), result.trackB)
    }

    fun preservesFractionalMillisecondsAtOtherSampleRates() {
        val result = alignFromOnsets(shortArrayOf(4), 0, shortArrayOf(0, 8), 1, 44_100)

        assertEquals(1, result.originalOffsetFrames)
        assertDoubleEquals(0.022675736961451247, result.originalOffsetMs, 1e-12)
    }

    fun doesNotModifyOrShareStorageWithInputArrays() {
        val trackA = shortArrayOf(1_000, -1_000)
        val trackB = shortArrayOf(2_000, -2_000)
        val originalA = trackA.copyOf()
        val originalB = trackB.copyOf()

        val result = alignFromOnsets(trackA, 0, trackB, 0, 48_000)

        assertContentEquals(originalA, result.trackA)
        assertContentEquals(originalB, result.trackB)
        assertNotSame(trackA, result.trackA)
        assertNotSame(trackB, result.trackB)
        assertNotSame(result.trackA, result.trackB)
        result.trackA[0] = 0
        result.trackB[0] = 0
        assertContentEquals(originalA, trackA)
        assertContentEquals(originalB, trackB)
    }

    fun rejectsNegativeAndOutOfBoundsOnsetA() {
        val track = shortArrayOf(1, 2)
        for (onset in intArrayOf(-1, track.size, Int.MIN_VALUE, Int.MAX_VALUE)) {
            assertFailsWith<IllegalArgumentException> {
                alignFromOnsets(track, onset, track, 0, 48_000)
            }
        }
    }

    fun rejectsNegativeAndOutOfBoundsOnsetB() {
        val track = shortArrayOf(1, 2)
        for (onset in intArrayOf(-1, track.size, Int.MIN_VALUE, Int.MAX_VALUE)) {
            assertFailsWith<IllegalArgumentException> {
                alignFromOnsets(track, 0, track, onset, 48_000)
            }
        }
    }

    fun rejectsEmptyTracksBecauseTheyCannotHaveAnOnset() {
        assertFailsWith<IllegalArgumentException> { alignFromOnsets(shortArrayOf(), 0, shortArrayOf(1), 0, 48_000) }
        assertFailsWith<IllegalArgumentException> { alignFromOnsets(shortArrayOf(1), 0, shortArrayOf(), 0, 48_000) }
        assertFailsWith<IllegalArgumentException> { alignFromOnsets(shortArrayOf(), 0, shortArrayOf(), 0, 48_000) }
    }

    fun rejectsZeroAndNegativeSampleRates() {
        for (sampleRate in intArrayOf(0, -1)) {
            assertFailsWith<IllegalArgumentException> {
                alignFromOnsets(shortArrayOf(1), 0, shortArrayOf(2), 0, sampleRate)
            }
        }
    }
}
