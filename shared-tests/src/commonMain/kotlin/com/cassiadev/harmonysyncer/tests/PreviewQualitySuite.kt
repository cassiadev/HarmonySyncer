package com.cassiadev.harmonysyncer.tests

import com.cassiadev.harmonysyncer.audio.MixSettings
import com.cassiadev.harmonysyncer.audio.PcmClip
import com.cassiadev.harmonysyncer.audio.preparePreview
import com.cassiadev.harmonysyncer.audio.renderPreview
import com.cassiadev.harmonysyncer.audio.resamplePcmUp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

object PreviewQualitySuite {
    private const val SOURCE_RATE = 44_100
    private const val TARGET_RATE = 48_000
    private const val TONE_AMPLITUDE = 12_000.0
    private const val FIT_FRAMES = 9_600
    private const val REFERENCE_DIVISOR = 4
    private const val MAX_GAIN_ERROR_DB = 0.1
    private const val MAX_OTHER_CONTENT_DB = -60.0
    private const val MAX_DELAY_FRAMES = 0.01

    private val renderPaths: List<Pair<String, (PcmClip, PcmClip, MixSettings) -> PcmClip>> = listOf(
        "renderPreview" to { a, b, settings -> renderPreview(a, b, settings) },
        "preparePreview" to { a, b, settings -> preparePreview(a, b, settings) },
    )

    val tests: List<NamedTest> = listOf(
        NamedTest("startOffsetsLandOnTheRoundedFrameAtEveryMillisecond", ::startOffsetsLandOnTheRoundedFrameAtEveryMillisecond),
        NamedTest("resampledLengthsStayWithinHalfAFrameOfTheExactLength", ::resampledLengthsStayWithinHalfAFrameOfTheExactLength),
        NamedTest("twoFullScaleVoicesAtOneRateSurviveTheMixUnchanged", ::twoFullScaleVoicesAtOneRateSurviveTheMixUnchanged),
        NamedTest("tonesKeepTheirLevelThroughResampling", ::tonesKeepTheirLevelThroughResampling),
        NamedTest("sixtySecondToneKeepsItsTiming", ::sixtySecondToneKeepsItsTiming),
        NamedTest("overshootShowsUpAgainstTheUnclippedReference", ::overshootShowsUpAgainstTheUnclippedReference),
    )

    fun startOffsetsLandOnTheRoundedFrameAtEveryMillisecond() {
        for ((rateA, rateB) in listOf(44_100 to 44_100, 48_000 to 48_000, 44_100 to 48_000)) {
            val rate = maxOf(rateA, rateB)
            val a = PcmClip(shortArrayOf(2_000), rateA)
            val b = PcmClip(shortArrayOf(4_000), rateB)
            for ((path, render) in renderPaths) {
                for (ms in -300..300) {
                    val frames = ((abs(ms) * rate * 2L + 1_000) / 2_000).toInt()
                    val startA = if (ms < 0) frames else 0
                    val startB = if (ms > 0) frames else 0
                    val result = render(a, b, MixSettings(offsetMs = ms)).samples
                    val label = "$path $rateA+$rateB at $ms ms"
                    assertEquals(maxOf(startA, startB) + 1, result.size, label)
                    if (ms == 0) {
                        assertEquals(3_000.toShort(), result[0], label)
                    } else {
                        assertEquals(1_000.toShort(), result[startA], label)
                        assertEquals(2_000.toShort(), result[startB], label)
                    }
                }
            }
        }
    }

    fun resampledLengthsStayWithinHalfAFrameOfTheExactLength() {
        for (frames in listOf(1, 2, 147, 1_000, 44_099, 44_100, 44_101)) {
            val output = resamplePcmUp(PcmClip(ShortArray(frames), 44_100), 48_000) {}.samples.size
            assertTrue(abs(output * 44_100L - frames * 48_000L) * 2 <= 44_100, "$frames frames became $output")
        }
    }

    fun twoFullScaleVoicesAtOneRateSurviveTheMixUnchanged() {
        val rate = 48_000
        val full = ShortArray(rate / 4) { if (it % 48 < 24) Short.MAX_VALUE else (-Short.MAX_VALUE).toShort() }

        assertContentEquals(full, renderPreview(PcmClip(full, rate), PcmClip(full, rate), MixSettings()).samples)
    }

    fun tonesKeepTheirLevelThroughResampling() {
        for (frequency in listOf(100, 1_000, 5_000, 10_000, 15_000, 18_000, 19_000, 20_000, 21_000, 22_000)) {
            val tone = buildTone(frequency, SOURCE_RATE / 4)
            val output = resamplePcmUp(PcmClip(tone, SOURCE_RATE), TARGET_RATE) {}.samples
            val fit = fitTone(output, 1_200, FIT_FRAMES, frequency, TARGET_RATE)
            val gainDb = 20 * log10(fit.amplitude / TONE_AMPLITUDE)
            if (frequency <= 19_000) assertDoubleEquals(0.0, gainDb, MAX_GAIN_ERROR_DB, "gain at $frequency Hz")
            if (frequency <= 18_000) assertTrue(fit.residualDb <= MAX_OTHER_CONTENT_DB, "other content at $frequency Hz: ${fit.residualDb}")
        }
    }

    fun sixtySecondToneKeepsItsTiming() {
        for (frequency in listOf(1_000, 5_000)) {
            val tone = buildTone(frequency, 60 * SOURCE_RATE)
            val output = resamplePcmUp(PcmClip(tone, SOURCE_RATE), TARGET_RATE) {}.samples
            assertEquals(2_880_000, output.size)
            for (from in listOf(48_000, 1_440_000, 2_822_400)) {
                val fit = fitTone(output, from, FIT_FRAMES, frequency, TARGET_RATE)
                assertDoubleEquals(0.0, fit.delayFrames, MAX_DELAY_FRAMES, "delay at frame $from")
            }
        }
    }

    fun overshootShowsUpAgainstTheUnclippedReference() {
        val random = Random(1)
        val frames = SOURCE_RATE / 4
        val signals = linkedMapOf(
            "1 kHz sine" to ShortArray(frames) { (Short.MAX_VALUE * sin(2 * PI * 1_000 * it / SOURCE_RATE)).roundToInt().toShort() },
            "1 kHz square" to ShortArray(frames) { if (sin(2 * PI * 1_000 * it / SOURCE_RATE) >= 0) Short.MAX_VALUE else Short.MIN_VALUE },
            "noise" to ShortArray(frames) { (random.nextInt(65_536) + Short.MIN_VALUE).toShort() },
            "quarter rate" to ShortArray(frames) { if (it % 4 < 2) Short.MAX_VALUE else Short.MIN_VALUE },
        )
        for ((name, signal) in signals) {
            val reference = buildUnclippedReference(signal)
            val peak = reference.maxOf { abs(it) }
            val clipped = reference.count { abs(it) > Short.MAX_VALUE + REFERENCE_DIVISOR }
            val silence = PcmClip(ShortArray(reference.size), TARGET_RATE)
            val mixed = renderPreview(PcmClip(signal, SOURCE_RATE), silence, MixSettings()).samples
            val mixError = mixed.indices.maxOf { abs(mixed[it] - reference[it] / 2) }
            val peakDb = 20 * log10(peak / 32_768.0)
            assertEquals(reference.size, mixed.size, "$name mixed length")
            assertTrue(peak > 0, "$name peak should be positive")
            if (name == "1 kHz sine") {
                assertEquals(0, clipped, "$name should not clip through resampling")
            } else {
                assertTrue(clipped > 0, "$name should show Gibbs/resampler overshoot against the unclipped reference")
            }
            report("$name: estimated peak ${formatSignedDecimal(peakDb, 2)} dBFS, clipped frames $clipped of ${reference.size}, mix error $mixError")
        }
    }

    private fun report(line: String) = println("PreviewQuality: $line")

    private fun formatSignedDecimal(value: Double, decimals: Int): String {
        var scale = 1L
        repeat(decimals) { scale *= 10L }
        val scaled = (abs(value) * scale).roundToInt()
        val whole = scaled / scale
        val frac = (scaled % scale).toString().padStart(decimals, '0')
        val sign = if (value < 0) "-" else "+"
        return "$sign$whole.$frac"
    }

    private class ToneFit(val amplitude: Double, val delayFrames: Double, val residualDb: Double)

    private fun buildTone(frequency: Int, frames: Int) =
        ShortArray(frames) { (TONE_AMPLITUDE * sin(2 * PI * frequency * it / SOURCE_RATE)).roundToInt().toShort() }

    private fun fitTone(samples: ShortArray, from: Int, frames: Int, frequency: Int, rate: Int): ToneFit {
        val step = 2 * PI * frequency / rate
        val range = from until from + frames
        val sineWeight = range.sumOf { samples[it] * sin(step * it) } * 2 / frames
        val cosineWeight = range.sumOf { samples[it] * cos(step * it) } * 2 / frames
        val residual = sqrt(
            range.sumOf {
                val error = samples[it] - sineWeight * sin(step * it) - cosineWeight * cos(step * it)
                error * error
            } / frames,
        )
        val amplitude = hypot(sineWeight, cosineWeight)
        return ToneFit(
            amplitude = amplitude,
            delayFrames = -atan2(cosineWeight, sineWeight) / step,
            residualDb = 20 * log10(residual / (amplitude / sqrt(2.0))),
        )
    }

    private fun buildUnclippedReference(signal: ShortArray): IntArray {
        val quieter = ShortArray(signal.size) { (signal[it] / REFERENCE_DIVISOR).toShort() }
        val converted = resamplePcmUp(PcmClip(quieter, SOURCE_RATE), TARGET_RATE) {}.samples
        return IntArray(converted.size) { converted[it] * REFERENCE_DIVISOR }
    }
}
