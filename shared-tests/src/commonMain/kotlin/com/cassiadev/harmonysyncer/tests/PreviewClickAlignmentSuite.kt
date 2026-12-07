package com.cassiadev.harmonysyncer.tests

import com.cassiadev.harmonysyncer.audio.MixSettings
import com.cassiadev.harmonysyncer.audio.PcmClip
import com.cassiadev.harmonysyncer.audio.normalizePreviewRates
import com.cassiadev.harmonysyncer.audio.preparePreview
import com.cassiadev.harmonysyncer.audio.renderPreview
import kotlin.math.abs
import kotlin.test.assertEquals

object PreviewClickAlignmentSuite {
    private const val CLIP_SECONDS = 30
    private const val CLICK_START_SECONDS = 1
    private const val CLICK_END_MARGIN_SECONDS = 1

    val tests: List<NamedTest> = listOf(
        NamedTest("thirtySecondClipsKeepStartAndEndClicksOnTheSameOutputSample", ::thirtySecondClipsKeepStartAndEndClicksOnTheSameOutputSample),
        NamedTest("thirtySecondClipsStayAlignedWhenAPreviewReusesNormalizedClips", ::thirtySecondClipsStayAlignedWhenAPreviewReusesNormalizedClips),
    )

    fun thirtySecondClipsKeepStartAndEndClicksOnTheSameOutputSample() {
        assertClicksAligned { a, b, settings -> preparePreview(a, b, settings) }
        assertClicksAligned { a, b, settings -> renderPreview(a, b, settings) }
    }

    fun thirtySecondClipsStayAlignedWhenAPreviewReusesNormalizedClips() {
        assertClicksAligned { a, b, settings ->
            val (normalizedA, normalizedB) = normalizePreviewRates(a, b)
            preparePreview(normalizedA, normalizedB, settings)
        }
    }

    private fun assertClicksAligned(render: (PcmClip, PcmClip, MixSettings) -> PcmClip) {
        for ((rateA, rateB) in listOf(48_000 to 48_000, 44_100 to 48_000, 48_000 to 44_100)) {
            val a = buildClickTrack(rateA)
            val b = buildClickTrack(rateB)
            val rate = maxOf(rateA, rateB)
            val expected = listOf(CLICK_START_SECONDS * rate, (CLIP_SECONDS - CLICK_END_MARGIN_SECONDS) * rate)
            val onlyA = render(a, b, MixSettings(volumeB = 0f))
            val onlyB = render(a, b, MixSettings(volumeA = 0f))
            assertEquals(expected, findClickFrames(onlyA), "A clicks at $rateA + $rateB Hz")
            assertEquals(expected, findClickFrames(onlyB), "B clicks at $rateA + $rateB Hz")
        }
    }

    private fun buildClickTrack(rate: Int) = PcmClip(
        ShortArray(CLIP_SECONDS * rate).apply {
            this[CLICK_START_SECONDS * rate] = 20_000
            this[(CLIP_SECONDS - CLICK_END_MARGIN_SECONDS) * rate] = 20_000
        },
        rate,
    )

    private fun findClickFrames(clip: PcmClip): List<Int> {
        val half = clip.samples.size / 2
        fun findLoudestFrame(range: IntRange) = range.maxBy { abs(clip.samples[it].toInt()) }
        return listOf(findLoudestFrame(0 until half), findLoudestFrame(half until clip.samples.size))
    }
}
