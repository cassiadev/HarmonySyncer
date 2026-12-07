package com.cassiadev.harmonysyncer.tests

import com.cassiadev.harmonysyncer.audio.AUDIO_MAX_DURATION_SECONDS
import com.cassiadev.harmonysyncer.audio.MixSettings
import com.cassiadev.harmonysyncer.audio.PcmClip
import com.cassiadev.harmonysyncer.audio.normalizePreviewRates
import com.cassiadev.harmonysyncer.audio.preparePreview
import com.cassiadev.harmonysyncer.audio.renderPreview
import kotlin.math.abs
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

object PreviewLongFileSuite {
    private const val OUTPUT_RATE = 48_000
    private const val MAX_OFFSET_MS = 300

    private val renderPaths: List<Pair<String, (PcmClip, PcmClip, MixSettings) -> PcmClip>> = listOf(
        "preparePreview" to { a, b, settings -> preparePreview(a, b, settings) },
        "renderPreview" to { a, b, settings -> renderPreview(a, b, settings) },
        "normalized clips" to { a, b, settings ->
            val (normalizedA, normalizedB) = normalizePreviewRates(a, b)
            preparePreview(normalizedA, normalizedB, settings)
        },
    )

    val tests: List<NamedTest> = listOf(
        NamedTest("sameRateFilesKeepEveryFrameAtFullLengthAndWithTheLargestOffset", ::sameRateFilesKeepEveryFrameAtFullLengthAndWithTheLargestOffset),
        NamedTest("resampledFilesKeepAClickOnEverySecondAtFullLength", ::resampledFilesKeepAClickOnEverySecondAtFullLength),
    )

    fun sameRateFilesKeepEveryFrameAtFullLengthAndWithTheLargestOffset() {
        val a = buildPatternTrack(seed = 7_919)
        val b = buildPatternTrack(seed = 104_729)
        val offsetFrames = MAX_OFFSET_MS * OUTPUT_RATE / 1_000
        for ((path, render) in renderPaths) {
            assertContentEquals(
                buildExpectedOutput(a.samples, leadingSilence = 0),
                render(a, b, MixSettings(volumeB = 0f)).samples,
                "A through $path",
            )
            assertContentEquals(
                buildExpectedOutput(b.samples, leadingSilence = offsetFrames),
                render(a, b, MixSettings(volumeA = 0f, offsetMs = MAX_OFFSET_MS)).samples,
                "B delayed through $path",
            )
        }
    }

    fun resampledFilesKeepAClickOnEverySecondAtFullLength() {
        val a = buildClickTrack(44_100)
        val b = buildClickTrack(OUTPUT_RATE)
        val expected = (1 until AUDIO_MAX_DURATION_SECONDS).map { it * OUTPUT_RATE }
        for ((path, render) in renderPaths) {
            val onlyA = render(a, b, MixSettings(volumeB = 0f))
            assertEquals(AUDIO_MAX_DURATION_SECONDS * OUTPUT_RATE, onlyA.samples.size, "A length through $path")
            assertEquals(expected, findClickFrames(onlyA), "A clicks through $path")
            assertEquals(expected, findClickFrames(render(a, b, MixSettings(volumeA = 0f))), "B clicks through $path")
        }
    }

    private fun buildPatternTrack(seed: Long) = PcmClip(
        ShortArray(AUDIO_MAX_DURATION_SECONDS * OUTPUT_RATE) { (((it * seed) % 32_768) - 16_384).toInt().times(2).toShort() },
        OUTPUT_RATE,
    )

    private fun buildExpectedOutput(samples: ShortArray, leadingSilence: Int) = ShortArray(leadingSilence + samples.size) {
        if (it < leadingSilence) 0 else (samples[it - leadingSilence] / 2).toShort()
    }

    private fun buildClickTrack(rate: Int) = PcmClip(
        ShortArray(AUDIO_MAX_DURATION_SECONDS * rate).apply {
            for (second in 1 until AUDIO_MAX_DURATION_SECONDS) this[second * rate] = 20_000
        },
        rate,
    )

    private fun findClickFrames(clip: PcmClip) = (1 until AUDIO_MAX_DURATION_SECONDS).map { second ->
        (second * OUTPUT_RATE - OUTPUT_RATE / 2 until second * OUTPUT_RATE + OUTPUT_RATE / 2).maxBy { abs(clip.samples[it].toInt()) }
    }
}
