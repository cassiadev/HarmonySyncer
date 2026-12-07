package com.cassiadev.harmonysyncer.tests

import com.cassiadev.harmonysyncer.audio.AUDIO_MAX_FILE_BYTES
import com.cassiadev.harmonysyncer.audio.AUDIO_TOO_LARGE_MESSAGE
import com.cassiadev.harmonysyncer.audio.AUDIO_TOO_LONG_MESSAGE
import com.cassiadev.harmonysyncer.audio.LoadedAudioFile
import com.cassiadev.harmonysyncer.audio.PcmClip
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

interface M4aImportTestAdapter {
    suspend fun withFixture(fixtureName: String, suffix: String = ".m4a", block: suspend (FixtureFile) -> Unit)
}

interface FixtureFile {
    val displayName: String
    suspend fun load(): LoadedAudioFile
    fun readBytes(): ByteArray
    fun writeBytes(bytes: ByteArray)
    fun setFileLength(length: Long)
}

/** Shared M4A import contract executed against the same real AAC fixtures on both Android and iOS. */
class M4aImportContract(private val adapter: M4aImportTestAdapter) {
    val tests: List<NamedTest> = listOf(
        NamedTest("monoM4aRetainsItsDurationAndSignal", ::monoM4aRetainsItsDurationAndSignal),
        NamedTest("stereoM4aCombinesBothChannelsAtHalfGain", ::stereoM4aCombinesBothChannelsAtHalfGain),
        NamedTest("m4aHeaderIsRecognizedWithoutAFileExtension", ::m4aHeaderIsRecognizedWithoutAFileExtension),
        NamedTest("exactlySixtySecondsOfM4aIsAccepted", ::exactlySixtySecondsOfM4aIsAccepted),
        NamedTest("m4aLongerThanSixtySecondsIsRejected", ::m4aLongerThanSixtySecondsIsRejected),
        NamedTest("unsupportedM4aEncodingExplainsSupportedFormat", ::unsupportedM4aEncodingExplainsSupportedFormat),
        NamedTest("truncatedM4aIsRejectedAndTheNextImportStillWorks", ::truncatedM4aIsRejectedAndTheNextImportStillWorks),
        NamedTest("truncatedAudioPayloadIsRejectedInsteadOfImportingItsPrefix", ::truncatedAudioPayloadIsRejectedInsteadOfImportingItsPrefix),
        NamedTest("m4aLargerThanFileLimitIsRejectedBeforeDecoding", ::m4aLargerThanFileLimitIsRejectedBeforeDecoding),
    )

    fun monoM4aRetainsItsDurationAndSignal() = runBlocking {
        adapter.withFixture("mono-44100.m4a") { file ->
            val loaded = file.load()
            assertEquals(file.displayName, loaded.name)
            assertEquals(44_100, loaded.clip.sampleRate)
            assertEquals(44_100, loaded.clip.samples.size)
            assertTrue(measureToneAmplitude(loaded.clip, 1_000) > 10_000, "Decoded tone is missing")
        }
    }

    fun stereoM4aCombinesBothChannelsAtHalfGain() = runBlocking {
        adapter.withFixture("stereo-48000.m4a") { file ->
            val clip = file.load().clip
            assertEquals(48_000, clip.sampleRate)
            assertEquals(48_000, clip.samples.size)
            // Left contains a 12,000-amplitude 1 kHz tone; right a 6,000-amplitude 3 kHz tone.
            assertDoubleEquals(6_000.0, measureToneAmplitude(clip, 1_000), 600.0)
            assertDoubleEquals(3_000.0, measureToneAmplitude(clip, 3_000), 400.0)
        }
    }

    fun m4aHeaderIsRecognizedWithoutAFileExtension() = runBlocking {
        adapter.withFixture("mono-44100.m4a", ".bin") { file ->
            assertEquals(44_100, file.load().clip.samples.size)
        }
    }

    fun exactlySixtySecondsOfM4aIsAccepted() = runBlocking {
        adapter.withFixture("sixty-seconds.m4a") { file ->
            val clip = file.load().clip
            assertEquals(48_000, clip.sampleRate)
            assertEquals(2_880_000, clip.samples.size)
        }
    }

    fun m4aLongerThanSixtySecondsIsRejected() = runBlocking {
        adapter.withFixture("over-sixty-seconds.m4a") { file ->
            val failure = runCatching { file.load() }.exceptionOrNull()
            assertTrue(failure is IllegalArgumentException, "Expected IllegalArgumentException, got $failure")
            assertEquals(AUDIO_TOO_LONG_MESSAGE, failure.message)
        }
    }

    fun unsupportedM4aEncodingExplainsSupportedFormat() = runBlocking {
        adapter.withFixture("unsupported-alac.m4a") { file ->
            val failure = runCatching { file.load() }.exceptionOrNull()
            assertTrue(failure is IllegalArgumentException, "Expected IllegalArgumentException, got $failure")
            assertTrue(failure.message.orEmpty().contains("AAC"), "Unexpected message: ${failure.message}")
        }
    }

    fun truncatedM4aIsRejectedAndTheNextImportStillWorks() = runBlocking {
        adapter.withFixture("mono-44100.m4a") { file ->
            val valid = file.readBytes()
            file.writeBytes(valid.copyOf(100))
            assertTrue(runCatching { file.load() }.exceptionOrNull() is IllegalArgumentException)
            file.writeBytes(valid)
            assertEquals(44_100, file.load().clip.samples.size)
        }
    }

    fun truncatedAudioPayloadIsRejectedInsteadOfImportingItsPrefix() = runBlocking {
        adapter.withFixture("mono-44100.m4a") { file ->
            val valid = file.readBytes()
            // Keep the complete metadata but remove the end of the declared audio-data box.
            file.writeBytes(valid.copyOf(6_000))
            val failure = runCatching { file.load() }.exceptionOrNull()
            assertTrue(failure is IllegalArgumentException, "A truncated recording was imported as a shorter clip")
            file.writeBytes(valid)
            assertEquals(44_100, file.load().clip.samples.size)
        }
    }

    fun m4aLargerThanFileLimitIsRejectedBeforeDecoding() = runBlocking {
        adapter.withFixture("mono-44100.m4a") { file ->
            file.setFileLength(AUDIO_MAX_FILE_BYTES.toLong() + 1L)
            val failure = runCatching { file.load() }.exceptionOrNull()
            assertTrue(failure is IllegalArgumentException, "Expected IllegalArgumentException, got $failure")
            assertEquals(AUDIO_TOO_LARGE_MESSAGE, failure.message)
        }
    }

    private fun measureToneAmplitude(clip: PcmClip, frequency: Int): Double {
        val start = clip.sampleRate / 10
        val end = clip.sampleRate * 9 / 10
        return abs((start until end).sumOf {
            clip.samples[it] * sin(2 * PI * frequency * it / clip.sampleRate)
        } * 2 / (end - start))
    }
}
