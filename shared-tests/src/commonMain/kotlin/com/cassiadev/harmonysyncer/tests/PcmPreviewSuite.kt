package com.cassiadev.harmonysyncer.tests

import com.cassiadev.harmonysyncer.audio.MixSettings
import com.cassiadev.harmonysyncer.audio.PCM_MAX_SAMPLE_RATE
import com.cassiadev.harmonysyncer.audio.PcmClip
import com.cassiadev.harmonysyncer.audio.mixPcm16
import com.cassiadev.harmonysyncer.audio.normalizePreviewRates
import com.cassiadev.harmonysyncer.audio.preparePreview
import com.cassiadev.harmonysyncer.audio.renderPreview
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

object PcmPreviewSuite {
    val tests: List<NamedTest> = listOf(
        NamedTest("positiveOffsetDelaysBWithSilenceAndPreservesBothEnds", ::positiveOffsetDelaysBWithSilenceAndPreservesBothEnds),
        NamedTest("negativeOffsetDelaysASoBStartsEarlierWithoutDiscardingSamples", ::negativeOffsetDelaysASoBStartsEarlierWithoutDiscardingSamples),
        NamedTest("zeroOffsetMatchesTheExistingMixerAndPreservesItsRounding", ::zeroOffsetMatchesTheExistingMixerAndPreservesItsRounding),
        NamedTest("millisecondsUseTheClipSampleRateAndNearestFrameRounding", ::millisecondsUseTheClipSampleRateAndNearestFrameRounding),
        NamedTest("oneMillisecondIsFortyEightFramesAt48kHz", ::oneMillisecondIsFortyEightFramesAt48kHz),
        NamedTest("volumesApplyIndependentlyWithExistingHalfGainHeadroom", ::volumesApplyIndependentlyWithExistingHalfGainHeadroom),
        NamedTest("renderingAndPreparingDoNotModifyOrReuseTheSourceBuffers", ::renderingAndPreparingDoNotModifyOrReuseTheSourceBuffers),
        NamedTest("rejectsEmptyClipsAndNonpositiveRates", ::rejectsEmptyClipsAndNonpositiveRates),
        NamedTest("rejectsUnsupportedRatesBeforeOffsetAllocationOrOnsetAlignment", ::rejectsUnsupportedRatesBeforeOffsetAllocationOrOnsetAlignment),
        NamedTest("acceptsTheMaximumSupportedSampleRate", ::acceptsTheMaximumSupportedSampleRate),
        NamedTest("rejectsInvalidVolumesOnEitherTrack", ::rejectsInvalidVolumesOnEitherTrack),
        NamedTest("acceptsTheOffsetLimitsAndRejectsOffsetsOutsideThem", ::acceptsTheOffsetLimitsAndRejectsOffsetsOutsideThem),
        NamedTest("suppliedOnsetCorrectionHappensBeforeTheManualAdjustmentExactlyOnce", ::suppliedOnsetCorrectionHappensBeforeTheManualAdjustmentExactlyOnce),
        NamedTest("defaultZeroOnsetsRetainTheOriginalLeadingSilence", ::defaultZeroOnsetsRetainTheOriginalLeadingSilence),
        NamedTest("differentRatesPreserveDurationPitchAndSourceSamplesWhenMixed", ::differentRatesPreserveDurationPitchAndSourceSamplesWhenMixed),
        NamedTest("differentRatesApplyVolumesAndOffsetAtTheSharedRate", ::differentRatesApplyVolumesAndOffsetAtTheSharedRate),
        NamedTest("onsetsAreMeasuredInEachOriginalRateBeforeResampling", ::onsetsAreMeasuredInEachOriginalRateBeforeResampling),
        NamedTest("differentRatesStillRejectOnsetsOutsideOriginalClips", ::differentRatesStillRejectOnsetsOutsideOriginalClips),
        NamedTest("prepareRejectsOnsetsOutsideEitherClip", ::prepareRejectsOnsetsOutsideEitherClip),
        NamedTest("renderPadsOnlyTheDelayedTrackWhilePrepareFirstPadsBothToEqualLength", ::renderPadsOnlyTheDelayedTrackWhilePrepareFirstPadsBothToEqualLength),
        NamedTest("differentRatesAreValidatedBeforeEitherClipIsResampled", ::differentRatesAreValidatedBeforeEitherClipIsResampled),
        NamedTest("stopRequestEndsMixingWithoutWaitingForTheWholeMix", ::stopRequestEndsMixingWithoutWaitingForTheWholeMix),
        NamedTest("previewsFromNormalizedClipsEqualPreviewsFromTheOriginalClips", ::previewsFromNormalizedClipsEqualPreviewsFromTheOriginalClips),
        NamedTest("normalizingRejectsInvalidRatesBeforeResampling", ::normalizingRejectsInvalidRatesBeforeResampling),
    )

    fun positiveOffsetDelaysBWithSilenceAndPreservesBothEnds() {
        val result = renderPreview(
            buildClip(100, 200, 300),
            buildClip(400, 500, 600, 700),
            MixSettings(offsetMs = 2),
        )

        assertEquals(1_000, result.sampleRate)
        assertContentEquals(shortArrayOf(50, 100, 350, 250, 300, 350), result.samples)
    }

    fun negativeOffsetDelaysASoBStartsEarlierWithoutDiscardingSamples() {
        val result = renderPreview(
            buildClip(100, 200, 300, 400),
            buildClip(600, 800, 1_000),
            MixSettings(offsetMs = -2),
        )

        assertContentEquals(shortArrayOf(300, 400, 550, 100, 150, 200), result.samples)
    }

    fun zeroOffsetMatchesTheExistingMixerAndPreservesItsRounding() {
        val a = buildClip(1, -1, 3, -3, Short.MAX_VALUE.toInt(), Short.MIN_VALUE.toInt())
        val b = buildClip(0)

        val result = renderPreview(a, b, MixSettings())

        assertContentEquals(mixPcm16(a.samples, b.samples), result.samples)
        assertContentEquals(shortArrayOf(1, 0, 2, -1, 16_384, -16_384), result.samples)
    }

    fun millisecondsUseTheClipSampleRateAndNearestFrameRounding() {
        val a = PcmClip(shortArrayOf(0), 44_100)
        val b = PcmClip(shortArrayOf(2_000), 44_100)

        val oneMillisecond = renderPreview(a, b, MixSettings(offsetMs = 1))
        val fiveMilliseconds = renderPreview(a, b, MixSettings(offsetMs = 5))
        val negativeFive = renderPreview(b, a, MixSettings(offsetMs = -5))

        assertEquals(45, oneMillisecond.samples.size)
        assertEquals(1_000.toShort(), oneMillisecond.samples[44])
        assertEquals(222, fiveMilliseconds.samples.size)
        assertEquals(1_000.toShort(), fiveMilliseconds.samples[221])
        assertContentEquals(fiveMilliseconds.samples, negativeFive.samples)
    }

    fun oneMillisecondIsFortyEightFramesAt48kHz() {
        val result = renderPreview(
            PcmClip(shortArrayOf(2_000), 48_000),
            PcmClip(shortArrayOf(4_000), 48_000),
            MixSettings(offsetMs = 1),
        )

        assertEquals(49, result.samples.size)
        assertEquals(1_000.toShort(), result.samples[0])
        assertEquals(2_000.toShort(), result.samples[48])
        assertContentEquals(ShortArray(47), result.samples.copyOfRange(1, 48))
    }

    fun volumesApplyIndependentlyWithExistingHalfGainHeadroom() {
        val a = buildClip(10_000, -10_000)
        val b = buildClip(6_000, -6_000)

        assertContentEquals(shortArrayOf(3_000, -3_000), renderPreview(a, b, MixSettings(volumeA = 0f)).samples)
        assertContentEquals(shortArrayOf(5_000, -5_000), renderPreview(a, b, MixSettings(volumeB = 0f)).samples)
        assertContentEquals(shortArrayOf(0, 0), renderPreview(a, b, MixSettings(0f, 0f)).samples)
        assertContentEquals(shortArrayOf(4_000, -4_000), renderPreview(a, b, MixSettings(0.5f, 0.5f)).samples)
    }

    fun renderingAndPreparingDoNotModifyOrReuseTheSourceBuffers() {
        val a = buildClip(100, 200, 300)
        val b = buildClip(400, 500, 600, 700)
        val originalA = a.samples.copyOf()
        val originalB = b.samples.copyOf()

        val rendered = renderPreview(a, b, MixSettings(offsetMs = -2))
        val prepared = preparePreview(a, b, MixSettings(offsetMs = 2), onsetA = 1, onsetB = 2)

        assertNotSame(a.samples, rendered.samples)
        assertNotSame(b.samples, rendered.samples)
        assertNotSame(a.samples, prepared.samples)
        assertNotSame(b.samples, prepared.samples)
        rendered.samples.fill(0)
        prepared.samples.fill(0)
        assertContentEquals(originalA, a.samples)
        assertContentEquals(originalB, b.samples)
    }

    fun rejectsEmptyClipsAndNonpositiveRates() {
        val valid = buildClip(100)
        val invalid = listOf(
            PcmClip(shortArrayOf(), 1_000),
            PcmClip(shortArrayOf(100), 0),
            PcmClip(shortArrayOf(100), -1),
        )

        for (badClip in invalid) {
            assertFailsWith<IllegalArgumentException> { renderPreview(badClip, valid, MixSettings()) }
            assertFailsWith<IllegalArgumentException> { renderPreview(valid, badClip, MixSettings()) }
            assertFailsWith<IllegalArgumentException> { preparePreview(badClip, valid, MixSettings()) }
            assertFailsWith<IllegalArgumentException> { preparePreview(valid, badClip, MixSettings()) }
        }
    }

    fun rejectsUnsupportedRatesBeforeOffsetAllocationOrOnsetAlignment() {
        for (rate in intArrayOf(PCM_MAX_SAMPLE_RATE + 1, Int.MAX_VALUE)) {
            val a = PcmClip(shortArrayOf(100), rate)
            val b = PcmClip(shortArrayOf(200), rate)
            for (offset in intArrayOf(-300, 300)) {
                val renderedFailure = assertFailsWith<IllegalArgumentException> {
                    renderPreview(a, b, MixSettings(offsetMs = offset))
                }
                val preparedFailure = assertFailsWith<IllegalArgumentException> {
                    preparePreview(a, b, MixSettings(offsetMs = offset), onsetA = -1, onsetB = 10)
                }
                assertEquals("음원의 샘플레이트는 1~192,000Hz여야 합니다.", renderedFailure.message)
                assertEquals(renderedFailure.message, preparedFailure.message)
            }
        }
    }

    fun acceptsTheMaximumSupportedSampleRate() {
        val result = renderPreview(
            PcmClip(shortArrayOf(2_000), PCM_MAX_SAMPLE_RATE),
            PcmClip(shortArrayOf(4_000), PCM_MAX_SAMPLE_RATE),
            MixSettings(offsetMs = 300),
        )

        assertEquals(PCM_MAX_SAMPLE_RATE, result.sampleRate)
        assertEquals(57_601, result.samples.size)
        assertEquals(1_000.toShort(), result.samples.first())
        assertEquals(2_000.toShort(), result.samples.last())
    }

    fun rejectsInvalidVolumesOnEitherTrack() {
        val invalid = floatArrayOf(-0.01f, 1.01f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)
        for (volume in invalid) {
            for (settings in listOf(MixSettings(volumeA = volume), MixSettings(volumeB = volume))) {
                assertFailsWith<IllegalArgumentException> { renderPreview(buildClip(100), buildClip(200), settings) }
                assertFailsWith<IllegalArgumentException> { preparePreview(buildClip(100), buildClip(200), settings) }
            }
        }
    }

    fun acceptsTheOffsetLimitsAndRejectsOffsetsOutsideThem() {
        for (offset in intArrayOf(-300, 300)) {
            val result = renderPreview(buildClip(100), buildClip(200), MixSettings(offsetMs = offset))
            assertEquals(301, result.samples.size)
        }
        for (offset in intArrayOf(-301, 301, Int.MIN_VALUE, Int.MAX_VALUE)) {
            assertFailsWith<IllegalArgumentException> {
                renderPreview(buildClip(100), buildClip(200), MixSettings(offsetMs = offset))
            }
            assertFailsWith<IllegalArgumentException> {
                preparePreview(buildClip(100), buildClip(200), MixSettings(offsetMs = offset))
            }
        }
    }

    fun suppliedOnsetCorrectionHappensBeforeTheManualAdjustmentExactlyOnce() {
        val a = buildClip(9_000, 8_000, 100, 200, 300)
        val b = buildClip(7_000, 6_000, 5_000, 400, 500, 600, 700)

        val result = preparePreview(a, b, MixSettings(offsetMs = 2), onsetA = 2, onsetB = 3)

        assertContentEquals(shortArrayOf(50, 100, 350, 250, 300, 350), result.samples)
    }

    fun defaultZeroOnsetsRetainTheOriginalLeadingSilence() {
        val a = buildClip(0, 0, 2_000)
        val b = buildClip(0, 4_000)

        val result = preparePreview(a, b, MixSettings())

        assertContentEquals(shortArrayOf(0, 2_000, 1_000), result.samples)
    }

    fun differentRatesPreserveDurationPitchAndSourceSamplesWhenMixed() {
        val source = ShortArray(44_100) { (12_000 * sin(2 * PI * 1_000 * it / 44_100)).roundToInt().toShort() }
        val original = source.copyOf()
        val result = preparePreview(
            PcmClip(source, 44_100),
            PcmClip(ShortArray(48_000), 48_000),
            MixSettings(),
        )

        assertEquals(48_000, result.sampleRate)
        assertEquals(48_000, result.samples.size)
        // Compare against the independently generated tone, avoiding filter edge transients.
        val meanError = (100 until 47_900).sumOf {
            abs(result.samples[it] - 6_000 * sin(2 * PI * 1_000 * it / 48_000))
        } / 47_800
        assertTrue(meanError < 10, "Resampling changed the tone: mean error $meanError")
        assertContentEquals(original, source)
    }

    fun differentRatesApplyVolumesAndOffsetAtTheSharedRate() {
        val result = renderPreview(
            PcmClip(ShortArray(100) { 8_000 }, 1_000),
            PcmClip(ShortArray(200) { 4_000 }, 2_000),
            MixSettings(volumeA = 0.5f, volumeB = 0.25f, offsetMs = 25),
        )

        assertEquals(2_000, result.sampleRate)
        assertEquals(250, result.samples.size)
        assertContentEquals(ShortArray(50) { 2_000 }, result.samples.copyOfRange(0, 50))
        assertContentEquals(ShortArray(150) { 2_500 }, result.samples.copyOfRange(50, 200))
        assertContentEquals(ShortArray(50) { 500 }, result.samples.copyOfRange(200, 250))
    }

    fun onsetsAreMeasuredInEachOriginalRateBeforeResampling() {
        val result = preparePreview(
            PcmClip(ShortArray(150) { 4_000 }, 1_000),
            PcmClip(ShortArray(300) { 8_000 }, 2_000),
            MixSettings(),
            onsetA = 100,
            onsetB = 200,
        )

        assertEquals(2_000, result.sampleRate)
        assertContentEquals(ShortArray(100) { 6_000 }, result.samples)
    }

    fun differentRatesStillRejectOnsetsOutsideOriginalClips() {
        for (onset in intArrayOf(-1, 2)) {
            assertFailsWith<IllegalArgumentException> {
                preparePreview(
                    PcmClip(shortArrayOf(100, 200), 24_000),
                    PcmClip(shortArrayOf(300, 400), 48_000),
                    MixSettings(),
                    onsetA = onset,
                )
            }
        }
    }

    fun prepareRejectsOnsetsOutsideEitherClip() {
        for (onset in intArrayOf(-1, 2)) {
            assertFailsWith<IllegalArgumentException> {
                preparePreview(buildClip(100, 200), buildClip(300, 400), MixSettings(), onsetA = onset)
            }
            assertFailsWith<IllegalArgumentException> {
                preparePreview(buildClip(100, 200), buildClip(300, 400), MixSettings(), onsetB = onset)
            }
        }
    }

    fun renderPadsOnlyTheDelayedTrackWhilePrepareFirstPadsBothToEqualLength() {
        val later = MixSettings(offsetMs = 2)
        assertContentEquals(
            shortArrayOf(50, 100, 450, 600, 500),
            renderPreview(buildClip(100, 200, 300, 400), buildClip(600, 800, 1_000), later).samples,
        )
        assertContentEquals(
            shortArrayOf(50, 100, 450, 600, 500, 0),
            preparePreview(buildClip(100, 200, 300, 400), buildClip(600, 800, 1_000), later).samples,
        )

        val earlier = MixSettings(offsetMs = -2)
        assertContentEquals(
            shortArrayOf(50, 100, 450, 600, 500),
            renderPreview(buildClip(600, 800, 1_000), buildClip(100, 200, 300, 400), earlier).samples,
        )
        assertContentEquals(
            shortArrayOf(50, 100, 450, 600, 500, 0),
            preparePreview(buildClip(600, 800, 1_000), buildClip(100, 200, 300, 400), earlier).samples,
        )
    }

    fun differentRatesAreValidatedBeforeEitherClipIsResampled() {
        val invalidPairs = listOf(
            PcmClip(shortArrayOf(100), 0) to PcmClip(shortArrayOf(200), 48_000),
            PcmClip(shortArrayOf(100), 48_000) to PcmClip(shortArrayOf(200), PCM_MAX_SAMPLE_RATE + 1),
        )
        for ((a, b) in invalidPairs) {
            val rendered = assertFailsWith<IllegalArgumentException> { renderPreview(a, b, MixSettings()) }
            val prepared = assertFailsWith<IllegalArgumentException> { preparePreview(a, b, MixSettings()) }
            assertEquals("음원의 샘플레이트는 1~192,000Hz여야 합니다.", rendered.message)
            assertEquals(rendered.message, prepared.message)
        }
    }

    fun stopRequestEndsMixingWithoutWaitingForTheWholeMix() {
        // Equal rates skip resampling, so only the mixing loop can see the request.
        var checks = 0
        assertFailsWith<CancellationException> {
            preparePreview(buildClip(100, 200), buildClip(300), MixSettings()) {
                checks++
                throw CancellationException("stopped")
            }
        }
        assertEquals(1, checks)
    }

    fun previewsFromNormalizedClipsEqualPreviewsFromTheOriginalClips() {
        val a = PcmClip(ShortArray(441) { (sin(it * 0.3) * 9_000).roundToInt().toShort() }, 44_100)
        val b = PcmClip(ShortArray(500) { (sin(it * 0.17) * 7_000).roundToInt().toShort() }, 48_000)

        val (normalizedA, normalizedB) = normalizePreviewRates(a, b)

        assertEquals(48_000, normalizedA.sampleRate)
        assertTrue(normalizedB === b)
        for (offsetMs in listOf(-3, 0, 2)) {
            val settings = MixSettings(volumeA = 0.3f, volumeB = 0.7f, offsetMs = offsetMs)
            assertContentEquals(
                preparePreview(a, b, settings).samples,
                preparePreview(normalizedA, normalizedB, settings).samples,
            )
        }
    }

    fun normalizingRejectsInvalidRatesBeforeResampling() {
        val error = assertFailsWith<IllegalArgumentException> {
            normalizePreviewRates(PcmClip(shortArrayOf(1), 0), PcmClip(shortArrayOf(1), 48_000))
        }
        assertEquals("음원의 샘플레이트는 1~192,000Hz여야 합니다.", error.message)
    }

    private fun buildClip(vararg samples: Int): PcmClip =
        PcmClip(ShortArray(samples.size) { samples[it].toShort() }, 1_000)
}
