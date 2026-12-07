package com.cassiadev.harmonysyncer.tests

import com.cassiadev.harmonysyncer.audio.mixPcm16
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame

object PcmMixerSuite {
    val tests: List<NamedTest> = listOf(
        NamedTest("mixesTwoTracksWithEqualGain", ::mixesTwoTracksWithEqualGain),
        NamedTest("padsShorterBTrackWithSilence", ::padsShorterBTrackWithSilence),
        NamedTest("padsShorterATrackWithSilence", ::padsShorterATrackWithSilence),
        NamedTest("defaultGainsPreserveIdenticalSamplesAtPcm16Limits", ::defaultGainsPreserveIdenticalSamplesAtPcm16Limits),
        NamedTest("saturatesHighGainSamplesToPcm16LimitsWithoutWraparound", ::saturatesHighGainSamplesToPcm16LimitsWithoutWraparound),
        NamedTest("appliesEachCustomGainToItsOwnTrack", ::appliesEachCustomGainToItsOwnTrack),
        NamedTest("roundsFractionalSamplesWithTiesTowardPositiveInfinity", ::roundsFractionalSamplesWithTiesTowardPositiveInfinity),
        NamedTest("zeroGainMutesTheCorrespondingTrack", ::zeroGainMutesTheCorrespondingTrack),
        NamedTest("handlesOneOrBothInputsBeingEmpty", ::handlesOneOrBothInputsBeingEmpty),
        NamedTest("doesNotModifyOrShareStorageWithInputArrays", ::doesNotModifyOrShareStorageWithInputArrays),
        NamedTest("rejectsNegativeAndNonFiniteGainsForEitherTrack", ::rejectsNegativeAndNonFiniteGainsForEitherTrack),
        NamedTest("largeFiniteGainsDoNotOverflowBeforeSamplesAreCombined", ::largeFiniteGainsDoNotOverflowBeforeSamplesAreCombined),
    )

    fun mixesTwoTracksWithEqualGain() {
        val result = mixPcm16(
            shortArrayOf(10_000, -10_000, 4_000),
            shortArrayOf(6_000, -6_000, 0),
        )

        assertContentEquals(shortArrayOf(8_000, -8_000, 2_000), result)
    }

    fun padsShorterBTrackWithSilence() {
        val result = mixPcm16(shortArrayOf(10_000, 10_000), shortArrayOf(6_000))

        assertContentEquals(shortArrayOf(8_000, 5_000), result)
    }

    fun padsShorterATrackWithSilence() {
        val result = mixPcm16(shortArrayOf(10_000), shortArrayOf(6_000, -6_000))

        assertContentEquals(shortArrayOf(8_000, -3_000), result)
    }

    fun defaultGainsPreserveIdenticalSamplesAtPcm16Limits() {
        val track = shortArrayOf(Short.MAX_VALUE, Short.MIN_VALUE)

        assertContentEquals(track, mixPcm16(track, track))
    }

    fun saturatesHighGainSamplesToPcm16LimitsWithoutWraparound() {
        val track = shortArrayOf(Short.MAX_VALUE, Short.MIN_VALUE)

        val result = mixPcm16(track, track, gainA = 1f, gainB = 1f)

        assertContentEquals(shortArrayOf(Short.MAX_VALUE, Short.MIN_VALUE), result)
    }

    fun appliesEachCustomGainToItsOwnTrack() {
        val result = mixPcm16(
            trackA = shortArrayOf(10_000, -10_000),
            trackB = shortArrayOf(6_000, -6_000),
            gainA = 0.25f,
            gainB = 0.75f,
        )

        assertContentEquals(shortArrayOf(7_000, -7_000), result)
    }

    fun roundsFractionalSamplesWithTiesTowardPositiveInfinity() {
        val result = mixPcm16(shortArrayOf(1, -1, 3, -3), shortArrayOf())

        assertContentEquals(shortArrayOf(1, 0, 2, -1), result)
    }

    fun zeroGainMutesTheCorrespondingTrack() {
        val trackA = shortArrayOf(10_000, -10_000)
        val trackB = shortArrayOf(6_000, -6_000)

        assertContentEquals(trackB, mixPcm16(trackA, trackB, gainA = 0f, gainB = 1f))
        assertContentEquals(trackA, mixPcm16(trackA, trackB, gainA = 1f, gainB = 0f))
        assertContentEquals(shortArrayOf(0, 0), mixPcm16(trackA, trackB, gainA = 0f, gainB = 0f))
    }

    fun handlesOneOrBothInputsBeingEmpty() {
        assertContentEquals(shortArrayOf(), mixPcm16(shortArrayOf(), shortArrayOf()))
        assertContentEquals(shortArrayOf(5_000), mixPcm16(shortArrayOf(10_000), shortArrayOf()))
        assertContentEquals(shortArrayOf(-3_000), mixPcm16(shortArrayOf(), shortArrayOf(-6_000)))
    }

    fun doesNotModifyOrShareStorageWithInputArrays() {
        val trackA = shortArrayOf(10_000, -10_000)
        val trackB = shortArrayOf(6_000)
        val originalA = trackA.copyOf()
        val originalB = trackB.copyOf()

        val result = mixPcm16(trackA, trackB)

        assertNotSame(trackA, result)
        assertNotSame(trackB, result)
        result[0] = 0
        assertContentEquals(originalA, trackA)
        assertContentEquals(originalB, trackB)
    }

    fun rejectsNegativeAndNonFiniteGainsForEitherTrack() {
        val invalidGains = floatArrayOf(-0.1f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)
        for (gain in invalidGains) {
            assertFailsWith<IllegalArgumentException> { mixPcm16(shortArrayOf(1), shortArrayOf(2), gainA = gain) }
            assertFailsWith<IllegalArgumentException> { mixPcm16(shortArrayOf(1), shortArrayOf(2), gainB = gain) }
        }
    }

    fun largeFiniteGainsDoNotOverflowBeforeSamplesAreCombined() {
        val result = mixPcm16(
            trackA = shortArrayOf(2, 2, -2),
            trackB = shortArrayOf(-2, 2, -2),
            gainA = Float.MAX_VALUE,
            gainB = Float.MAX_VALUE,
        )

        assertContentEquals(shortArrayOf(0, Short.MAX_VALUE, Short.MIN_VALUE), result)
    }
}
