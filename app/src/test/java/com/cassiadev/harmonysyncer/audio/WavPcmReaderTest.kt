package com.cassiadev.harmonysyncer.audio

import com.cassiadev.harmonysyncer.tests.WavPcmParserSuite
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class WavPcmReaderTest {
    @Test fun `the byte array entry point decodes the complete wave and rejects trailing data`() =
        WavPcmParserSuite.byteArrayEntryPointDecodesCompleteWaveAndRejectsTrailingData()

    @Test fun `decodes signed little endian samples at the declared sample rate`() =
        WavPcmParserSuite.decodesSignedLittleEndianSamplesAtDeclaredSampleRate()

    @Test fun `decodes samples from fixed little endian bytes`() =
        WavPcmParserSuite.decodesSamplesFromFixedLittleEndianBytes()

    @Test fun `supports data appearing before the format chunk`() =
        WavPcmParserSuite.supportsDataAppearingBeforeTheFormatChunk()

    @Test fun `scans unknown chunks and odd padding before and after audio`() =
        WavPcmParserSuite.scansUnknownChunksAndOddPaddingBeforeAndAfterAudio()

    @Test fun `accepts PCM format extensions with their declared length`() =
        WavPcmParserSuite.acceptsPcmFormatExtensionsWithTheirDeclaredLength()

    @Test fun `limit messages state the problem and the fix`() =
        WavPcmParserSuite.limitMessagesStateTheProblemAndTheFix()

    @Test fun `accepts exactly sixty seconds and rejects one extra sample`() =
        WavPcmParserSuite.acceptsExactlySixtySecondsAndRejectsOneExtraSample()

    @Test fun `checks duration when data precedes format information`() =
        WavPcmParserSuite.checksDurationWhenDataPrecedesFormatInformation()

    @Test fun `accepts a full minute at the maximum supported sample rate`() =
        WavPcmParserSuite.acceptsFullMinuteAtMaximumSupportedSampleRate()

    @Test fun `rejects files over the total limit before reading chunk data`() =
        WavPcmParserSuite.rejectsFilesOverTotalLimitBeforeReadingChunkData()

    @Test fun `rejects unsigned riff lengths without overflow`() =
        WavPcmParserSuite.rejectsUnsignedRiffLengthsWithoutOverflow()

    @Test fun `includes unknown chunks in the total file bound`() =
        WavPcmParserSuite.includesUnknownChunksInTotalFileBound()

    @Test fun `rejects every truncated initial header`() =
        WavPcmParserSuite.rejectsEveryTruncatedInitialHeader()

    @Test fun `rejects truncated audio instead of filling missing samples`() =
        WavPcmParserSuite.rejectsTruncatedAudioInsteadOfFillingMissingSamples()

    @Test fun `detects truncated unknown chunks instead of trusting skip`() =
        WavPcmParserSuite.detectsTruncatedUnknownChunksInsteadOfTrustingSkip()

    @Test fun `rejects an odd chunk without its padding byte`() =
        WavPcmParserSuite.rejectsOddChunkWithoutItsPaddingByte()

    @Test fun `rejects a truncated chunk header inside the declared container`() =
        WavPcmParserSuite.rejectsTruncatedChunkHeaderInsideDeclaredContainer()

    @Test fun `rejects invalid signatures and container sizes`() =
        WavPcmParserSuite.rejectsInvalidSignaturesAndContainerSizes()

    @Test fun `rejects compressed extensible stereo and other bit depths`() =
        WavPcmParserSuite.rejectsCompressedExtensibleStereoAndOtherBitDepths()

    @Test fun `rejects invalid sample rates byte rates and block alignment`() =
        WavPcmParserSuite.rejectsInvalidSampleRatesByteRatesAndBlockAlignment()

    @Test fun `rejects oversized sample rates even with a consistent pcm header`() =
        WavPcmParserSuite.rejectsOversizedSampleRatesEvenWithConsistentPcmHeader()

    @Test fun `requires both format and audio chunks`() =
        WavPcmParserSuite.requiresBothFormatAndAudioChunks()

    @Test fun `rejects duplicate format and audio chunks`() =
        WavPcmParserSuite.rejectsDuplicateFormatAndAudioChunks()

    @Test fun `rejects empty and incomplete pcm samples`() =
        WavPcmParserSuite.rejectsEmptyAndIncompletePcmSamples()

    @Test fun `rejects truncated base and extension format information`() =
        WavPcmParserSuite.rejectsTruncatedBaseAndExtensionFormatInformation()

    @Test fun `rejects a chunk extending outside the riff container`() =
        WavPcmParserSuite.rejectsChunkExtendingOutsideRiffContainer()

    @Test fun `rejects bytes outside the declared container`() =
        WavPcmParserSuite.rejectsBytesOutsideDeclaredContainer()

    @Test fun `handles short reads and streams returning zero without hanging`() =
        WavPcmParserSuite.handlesShortReadsAndStreamsReturningZeroWithoutHanging()

    @Test fun `decodes samples correctly across the streaming buffer boundary`() =
        WavPcmParserSuite.decodesSamplesCorrectlyAcrossTheStreamingBufferBoundary()

    @Test
    fun `leaves stream ownership with the caller on success and failure`() {
        val valid = encodeWavPcm16(PcmClip(shortArrayOf(1), 48_000))
        for (bytes in listOf(valid, byteArrayOf())) {
            val stream = object : ByteArrayInputStream(bytes) {
                var closed = false

                override fun close() {
                    closed = true
                    super.close()
                }
            }
            if (bytes.isEmpty()) {
                assertThrows(IllegalArgumentException::class.java) { readWavPcm16(stream) }
            } else {
                readWavPcm16(stream)
            }
            assertFalse(stream.closed)
        }
    }

    @Test
    fun `propagates stream failures to the file loader`() {
        val stream = object : InputStream() {
            override fun read(): Int = throw IOException("provider failed")
        }

        assertThrows(IOException::class.java) { readWavPcm16(stream) }
    }
}
