package com.cassiadev.harmonysyncer.tests

import com.cassiadev.harmonysyncer.audio.AlignedTracks
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

object AlignedTracksSuite {
    val tests: List<NamedTest> = listOf(
        NamedTest("equalSampleContentsAndOffsetsHaveEqualValuesAndHashes", ::equalSampleContentsAndOffsetsHaveEqualValuesAndHashes),
        NamedTest("changeToEitherTrackOrEitherOffsetMakesResultsUnequal", ::changeToEitherTrackOrEitherOffsetMakesResultsUnequal),
        NamedTest("preservesDataClassEqualityAndHashConsistencyForNaNOffsets", ::preservesDataClassEqualityAndHashConsistencyForNaNOffsets),
        NamedTest("preservesDataClassDistinctionBetweenPositiveAndNegativeZeroOffsets", ::preservesDataClassDistinctionBetweenPositiveAndNegativeZeroOffsets),
    )

    fun equalSampleContentsAndOffsetsHaveEqualValuesAndHashes() {
        val first = AlignedTracks(shortArrayOf(1, -2), shortArrayOf(3, -4), 960, 20.0)
        val second = AlignedTracks(shortArrayOf(1, -2), shortArrayOf(3, -4), 960, 20.0)

        assertEquals(first, second)
        assertEquals(second, first)
        assertEquals(first.hashCode(), second.hashCode())
        assertTrue(hashSetOf(first).contains(second))
    }

    fun changeToEitherTrackOrEitherOffsetMakesResultsUnequal() {
        val original = AlignedTracks(shortArrayOf(1, -2), shortArrayOf(3, -4), 960, 20.0)

        assertNotEquals(original, original.copy(trackA = shortArrayOf(1, -3)))
        assertNotEquals(original, original.copy(trackB = shortArrayOf(3)))
        assertNotEquals(original, original.copy(originalOffsetFrames = 480))
        assertNotEquals(original, original.copy(originalOffsetMs = 10.0))
    }

    fun preservesDataClassEqualityAndHashConsistencyForNaNOffsets() {
        val first = AlignedTracks(shortArrayOf(1), shortArrayOf(2), 0, Double.NaN)
        val second = AlignedTracks(shortArrayOf(1), shortArrayOf(2), 0, Double.NaN)

        assertEquals(first, second)
        assertEquals(first.hashCode(), second.hashCode())
    }

    fun preservesDataClassDistinctionBetweenPositiveAndNegativeZeroOffsets() {
        val positiveZero = AlignedTracks(shortArrayOf(1), shortArrayOf(2), 0, 0.0)
        val negativeZero = positiveZero.copy(originalOffsetMs = -0.0)

        assertNotEquals(positiveZero, negativeZero)
    }
}
