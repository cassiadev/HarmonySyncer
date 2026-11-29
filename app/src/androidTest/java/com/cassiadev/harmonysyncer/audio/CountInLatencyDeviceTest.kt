package com.cassiadev.harmonysyncer.audio

import android.Manifest
import android.util.Log
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.cassiadev.harmonysyncer.MainActivity
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val BPM = 120
// The next bar's first beat: an accent like the count-in's, away from the take's first frame where the trim is.
private const val MEASURED_BEAT = 4L
private const val MIN_PEAK_TO_NOISE = 8
private const val TAKE_COUNT = 5

/**
 * Measures whether the count-in lands on the same sample in every take (design 9). Run it somewhere quiet.
 * Without earphones the clicks play from the speaker into the microphone; set the media volume to 70% or more.
 * With wired earphones plugged in, the clicks take the earphone path, as in a real take: hold the earbuds against
 * the microphone and set the volume to the maximum, or the clicks get lost in the room noise.
 */
class CountInLatencyDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Before
    fun grantMicrophone() {
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.RECORD_AUDIO)
    }

    private class Take(val take: RecordedTake, val captureMeasured: Boolean, val clickMeasured: Boolean)

    /** Records 2.5 s from the count-in; speaker clicks are allowed here only, through `recording = false`. */
    private fun recordCountIn(withClicks: Boolean): Take {
        val countIn = AtomicLong(0)
        val captureMeasured = AtomicBoolean(false)
        val clickMeasured = AtomicBoolean(false)
        // IO: the recorder blocks its thread while the count-in is decided on another.
        val take = runBlocking(Dispatchers.IO) {
            recordWithCountIn(
                clickDispatcher = Dispatchers.IO,
                recordTake = { anchor ->
                    val recorded = TakeRecorder(context).record(
                        openDraft = { null },
                        shouldStop = { countIn.get() != 0L && System.nanoTime() - countIn.get() > 2_500_000_000L },
                        onProgress = {},
                        anchor = anchor,
                    )
                    if (anchor.stamp.isCompleted) captureMeasured.set(anchor.stamp.await().measured)
                    recorded
                },
                playClicks = if (withClicks) {
                    { isArmed, shouldStop, onCountInStart ->
                        ClickTrackPlayer().play(MetronomeSettings(useForRecording = true, bpm = BPM), false, isArmed, shouldStop) { nanos, measured ->
                            clickMeasured.set(measured)
                            onCountInStart(nanos)
                        }
                    }
                } else {
                    null
                },
                nanoTime = System::nanoTime,
            ) { countIn.set(it) }
        }
        return Take(take, captureMeasured.get(), clickMeasured.get())
    }

    @Test
    fun countInClickLandsOnTheSameSampleEveryTake() {
        ActivityScenario.launch(MainActivity::class.java).use {
            val offsetsMs = (1..TAKE_COUNT).map { takeNumber ->
                val result = recordCountIn(withClicks = true)
                val clip = result.take.clip
                assertTrue("take $takeNumber: capture timestamp was not measured", result.captureMeasured)
                assertTrue("take $takeNumber: click timestamp was not measured", result.clickMeasured)
                val expected = clickFrameAt(MEASURED_BEAT, BPM, clip.sampleRate).toInt()
                val detection = findClickOnset(clip.samples, clip.sampleRate, expected)
                val onset = detection.onset
                if (onset == null) {
                    val waveform = runCatching { saveFailedCapture(clip, takeNumber) }.fold(
                        onSuccess = { "Waveform saved to $it." },
                        onFailure = { "Waveform could not be saved: $it." },
                    )
                    throw AssertionError(
                        "take $takeNumber: no click found near frame $expected. ${detection.diagnostic} $waveform",
                    )
                }
                (onset - expected) * 1_000.0 / clip.sampleRate
            }
            val spread = offsetsMs.max() - offsetsMs.min()
            val report = "offsets ms ${offsetsMs.map { "%.2f".format(it) }}, spread %.2f ms".format(spread)
            Log.i("CountInLatency", report)
            println("CountInLatency: $report")
            // Set with the user from the first measurement on a Galaxy M33: a 0.73 ms spread.
            assertTrue("start-up delay left in the takes: $report", spread <= 5.0)
        }
    }

    private fun saveFailedCapture(clip: PcmClip, takeNumber: Int): String {
        val name = "countin-failed-${System.currentTimeMillis()}-take-$takeNumber.wav"
        val wav = encodeWavPcm16(clip)
        // When supplied, Gradle pulls this directory from the device after the run.
        val testOutputPath = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
        if (testOutputPath != null) {
            val directory = File(testOutputPath)
            val file = File(directory, name)
            try {
                directory.mkdirs()
                file.writeBytes(wav)
                return file.absolutePath
            } catch (error: IOException) {
                Log.w("CountInLatency", "Could not write WAV to the test output directory", error)
            }
        }

        val directory = checkNotNull(context.getExternalFilesDir("measurements")) { "No measurements directory available" }
        val file = File(directory, name)
        file.writeBytes(wav)
        return file.absolutePath
    }

    @Test
    fun silentTakeHasNoClick() {
        ActivityScenario.launch(MainActivity::class.java).use {
            val clip = recordCountIn(withClicks = false).take.clip
            val expected = clickFrameAt(MEASURED_BEAT, BPM, clip.sampleRate).toInt()
            assertNull(findClickOnset(clip.samples, clip.sampleRate, expected).onset)
        }
    }
}

private data class ClickDetection(val onset: Int?, val diagnostic: String = "")

/**
 * Finds a recorded accent click expected near [expectedFrame]: the window from 50 ms before to 200 ms after it
 * must peak at 8× or more the RMS of the 250 ms before it, and the 20 ms from the first sample over 30% of that
 * peak must cross zero about as often as a 1 760 Hz tone (±25%). A miss carries its rejection reason and measurements.
 */
private fun findClickOnset(samples: ShortArray, sampleRate: Int, expectedFrame: Int): ClickDetection {
    val ms = sampleRate / 1_000
    val noise = (expectedFrame - 300 * ms) until (expectedFrame - 50 * ms)
    val window = (expectedFrame - 50 * ms) until minOf(expectedFrame + 200 * ms, samples.size)
    if (noise.first < 0 || window.isEmpty()) {
        return ClickDetection(null, "The search window is missing from the ${samples.size} recorded frames.")
    }
    val rms = sqrt(noise.sumOf { samples[it].toDouble() * samples[it] } / noise.count())
    val peak = window.maxOf { abs(samples[it].toInt()) }
    val onset = window.first { abs(samples[it].toInt()) >= 0.3 * peak }
    val length = sampleRate / 50
    val crossings = if (onset + length <= samples.size) {
        (onset + 1 until onset + length).count { (samples[it - 1] < 0) != (samples[it] < 0) }
    } else {
        null
    }
    val expected = 2 * 1_760 * length / sampleRate
    val expectedCrossings = (expected * 3 / 4)..(expected * 5 / 4)
    val reason = when {
        peak < MIN_PEAK_TO_NOISE * rms -> "Peak is below ${MIN_PEAK_TO_NOISE}× the noise RMS"
        crossings == null -> "Fewer than 20 ms of audio after the candidate"
        crossings !in expectedCrossings -> "Zero crossings are outside the expected range"
        else -> return ClickDetection(onset)
    }
    val noiseRms = "%.2f".format(Locale.ROOT, rms)
    val peakToNoise = if (rms == 0.0) "unavailable" else "%.2f×".format(Locale.ROOT, peak / rms)
    val diagnostic = "$reason. Peak $peak, noise RMS $noiseRms, peak/noise $peakToNoise, " +
        "candidate frame $onset, zero crossings ${crossings ?: "unavailable"} (expected $expectedCrossings)."
    return ClickDetection(null, diagnostic)
}
