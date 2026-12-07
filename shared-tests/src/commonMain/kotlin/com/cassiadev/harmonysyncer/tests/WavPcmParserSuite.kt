package com.cassiadev.harmonysyncer.tests

import com.cassiadev.harmonysyncer.audio.AUDIO_MAX_FILE_BYTES
import com.cassiadev.harmonysyncer.audio.AUDIO_TOO_LARGE_MESSAGE
import com.cassiadev.harmonysyncer.audio.AUDIO_TOO_LONG_MESSAGE
import com.cassiadev.harmonysyncer.audio.PCM_MAX_SAMPLE_RATE
import com.cassiadev.harmonysyncer.audio.readWavPcm16
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

object WavPcmParserSuite {
    val tests: List<NamedTest> = listOf(
        NamedTest("byteArrayEntryPointDecodesCompleteWaveAndRejectsTrailingData", ::byteArrayEntryPointDecodesCompleteWaveAndRejectsTrailingData),
        NamedTest("decodesSignedLittleEndianSamplesAtDeclaredSampleRate", ::decodesSignedLittleEndianSamplesAtDeclaredSampleRate),
        NamedTest("decodesSamplesFromFixedLittleEndianBytes", ::decodesSamplesFromFixedLittleEndianBytes),
        NamedTest("supportsDataAppearingBeforeTheFormatChunk", ::supportsDataAppearingBeforeTheFormatChunk),
        NamedTest("scansUnknownChunksAndOddPaddingBeforeAndAfterAudio", ::scansUnknownChunksAndOddPaddingBeforeAndAfterAudio),
        NamedTest("acceptsPcmFormatExtensionsWithTheirDeclaredLength", ::acceptsPcmFormatExtensionsWithTheirDeclaredLength),
        NamedTest("limitMessagesStateTheProblemAndTheFix", ::limitMessagesStateTheProblemAndTheFix),
        NamedTest("acceptsExactlySixtySecondsAndRejectsOneExtraSample", ::acceptsExactlySixtySecondsAndRejectsOneExtraSample),
        NamedTest("checksDurationWhenDataPrecedesFormatInformation", ::checksDurationWhenDataPrecedesFormatInformation),
        NamedTest("acceptsFullMinuteAtMaximumSupportedSampleRate", ::acceptsFullMinuteAtMaximumSupportedSampleRate),
        NamedTest("rejectsFilesOverTotalLimitBeforeReadingChunkData", ::rejectsFilesOverTotalLimitBeforeReadingChunkData),
        NamedTest("rejectsUnsignedRiffLengthsWithoutOverflow", ::rejectsUnsignedRiffLengthsWithoutOverflow),
        NamedTest("includesUnknownChunksInTotalFileBound", ::includesUnknownChunksInTotalFileBound),
        NamedTest("rejectsEveryTruncatedInitialHeader", ::rejectsEveryTruncatedInitialHeader),
        NamedTest("rejectsTruncatedAudioInsteadOfFillingMissingSamples", ::rejectsTruncatedAudioInsteadOfFillingMissingSamples),
        NamedTest("detectsTruncatedUnknownChunksInsteadOfTrustingSkip", ::detectsTruncatedUnknownChunksInsteadOfTrustingSkip),
        NamedTest("rejectsOddChunkWithoutItsPaddingByte", ::rejectsOddChunkWithoutItsPaddingByte),
        NamedTest("rejectsTruncatedChunkHeaderInsideDeclaredContainer", ::rejectsTruncatedChunkHeaderInsideDeclaredContainer),
        NamedTest("rejectsInvalidSignaturesAndContainerSizes", ::rejectsInvalidSignaturesAndContainerSizes),
        NamedTest("rejectsCompressedExtensibleStereoAndOtherBitDepths", ::rejectsCompressedExtensibleStereoAndOtherBitDepths),
        NamedTest("rejectsInvalidSampleRatesByteRatesAndBlockAlignment", ::rejectsInvalidSampleRatesByteRatesAndBlockAlignment),
        NamedTest("rejectsOversizedSampleRatesEvenWithConsistentPcmHeader", ::rejectsOversizedSampleRatesEvenWithConsistentPcmHeader),
        NamedTest("requiresBothFormatAndAudioChunks", ::requiresBothFormatAndAudioChunks),
        NamedTest("rejectsDuplicateFormatAndAudioChunks", ::rejectsDuplicateFormatAndAudioChunks),
        NamedTest("rejectsEmptyAndIncompletePcmSamples", ::rejectsEmptyAndIncompletePcmSamples),
        NamedTest("rejectsTruncatedBaseAndExtensionFormatInformation", ::rejectsTruncatedBaseAndExtensionFormatInformation),
        NamedTest("rejectsChunkExtendingOutsideRiffContainer", ::rejectsChunkExtendingOutsideRiffContainer),
        NamedTest("rejectsBytesOutsideDeclaredContainer", ::rejectsBytesOutsideDeclaredContainer),
        NamedTest("handlesShortReadsAndStreamsReturningZeroWithoutHanging", ::handlesShortReadsAndStreamsReturningZeroWithoutHanging),
        NamedTest("decodesSamplesCorrectlyAcrossTheStreamingBufferBoundary", ::decodesSamplesCorrectlyAcrossTheStreamingBufferBoundary),
    )

    fun byteArrayEntryPointDecodesCompleteWaveAndRejectsTrailingData() {
        val bytes = buildWave(buildFormatChunk(rate = 44_100), buildDataChunk(shortArrayOf(-257, 1, 257)))

        val clip = readWavPcm16(bytes)

        assertEquals(44_100, clip.sampleRate)
        assertContentEquals(shortArrayOf(-257, 1, 257), clip.samples)
        assertFailsWith<IllegalArgumentException> { readWavPcm16(bytes + 1.toByte()) }
    }

    fun decodesSignedLittleEndianSamplesAtDeclaredSampleRate() {
        val samples = shortArrayOf(Short.MIN_VALUE, -1, 0, 1, Short.MAX_VALUE)
        for (rate in intArrayOf(8_000, 16_000, 44_100, 48_000, 96_000, 192_000)) {
            val clip = readWavPcm16(buildWave(buildFormatChunk(rate = rate), buildDataChunk(samples)))

            assertEquals(rate, clip.sampleRate)
            assertContentEquals(samples, clip.samples)
        }
    }

    fun decodesSamplesFromFixedLittleEndianBytes() {
        val data = byteArrayOf(0x01, 0x00, 0x00, 0x80.toByte(), 0xff.toByte(), 0x7f, 0x34, 0x12)
        val clip = readWavPcm16(buildWave(buildFormatChunk(), buildChunk("data", data)))

        assertContentEquals(shortArrayOf(1, Short.MIN_VALUE, Short.MAX_VALUE, 0x1234), clip.samples)
    }

    fun supportsDataAppearingBeforeTheFormatChunk() {
        val clip = readWavPcm16(buildWave(buildDataChunk(shortArrayOf(-123, 456)), buildFormatChunk()))

        assertContentEquals(shortArrayOf(-123, 456), clip.samples)
        assertEquals(48_000, clip.sampleRate)
    }

    fun scansUnknownChunksAndOddPaddingBeforeAndAfterAudio() {
        val clip = readWavPcm16(
            buildWave(
                buildChunk("JUNK", byteArrayOf(1, 2, 3)),
                buildFormatChunk(),
                buildChunk("LIST", byteArrayOf(4, 5)),
                buildDataChunk(shortArrayOf(42)),
                buildChunk("note", byteArrayOf(6)),
            ),
        )

        assertContentEquals(shortArrayOf(42), clip.samples)
    }

    fun acceptsPcmFormatExtensionsWithTheirDeclaredLength() {
        for (extension in listOf(byteArrayOf(), byteArrayOf(1, 2, 3))) {
            val clip = readWavPcm16(buildWave(buildFormatChunk(extension = extension), buildDataChunk(shortArrayOf(7))))

            assertContentEquals(shortArrayOf(7), clip.samples)
        }
    }

    fun limitMessagesStateTheProblemAndTheFix() {
        assertEquals("60초가 넘는 파일입니다. 60초 이하 파일을 선택해 주세요.", AUDIO_TOO_LONG_MESSAGE)
        assertEquals("파일이 너무 큽니다. 32 MiB 이하 파일을 선택해 주세요.", AUDIO_TOO_LARGE_MESSAGE)
    }

    fun acceptsExactlySixtySecondsAndRejectsOneExtraSample() {
        val rate = 8
        assertEquals(
            480,
            readWavPcm16(buildWave(buildFormatChunk(rate = rate), buildDataChunk(ShortArray(480)))).samples.size,
        )

        val exception = assertInvalid(buildWave(buildFormatChunk(rate = rate), buildDataChunk(ShortArray(481))))
        assertEquals(AUDIO_TOO_LONG_MESSAGE, exception.message)
    }

    fun checksDurationWhenDataPrecedesFormatInformation() {
        assertEquals(
            480,
            readWavPcm16(buildWave(buildDataChunk(ShortArray(480)), buildFormatChunk(rate = 8))).samples.size,
        )
        val exception = assertInvalid(buildWave(buildDataChunk(ShortArray(481)), buildFormatChunk(rate = 8)))

        assertEquals(AUDIO_TOO_LONG_MESSAGE, exception.message)
    }

    fun acceptsFullMinuteAtMaximumSupportedSampleRate() {
        val header = buildRiffHeader(23_040_036L) + buildFormatChunk(rate = 192_000) +
            encodeAscii("data") + encodeU32(23_040_000L)
        val totalBytes = header.size + 23_040_000
        var position = 0
        val clip = readWavPcm16(
            read = { target, start, count ->
                if (position >= totalBytes) {
                    -1
                } else if (position < header.size) {
                    val copy = minOf(count, header.size - position)
                    header.copyInto(target, start, position, position + copy)
                    position += copy
                    copy
                } else {
                    val copy = minOf(count, totalBytes - position)
                    target.fill(0, start, start + copy)
                    position += copy
                    copy
                }
            },
            readByte = {
                if (position >= totalBytes) {
                    -1
                } else if (position < header.size) {
                    header[position++].toInt() and 0xff
                } else {
                    position++
                    0
                }
            },
        )

        assertEquals(192_000, clip.sampleRate)
        assertEquals(11_520_000, clip.samples.size)
    }

    fun rejectsFilesOverTotalLimitBeforeReadingChunkData() {
        val header = buildRiffHeader(AUDIO_MAX_FILE_BYTES.toLong() - 7)
        var position = 0

        val exception = assertFailsWith<IllegalArgumentException> {
            readWavPcm16(
                read = { target, start, count ->
                    if (position >= header.size) -1 else {
                        val copy = minOf(count, header.size - position)
                        header.copyInto(target, start, position, position + copy)
                        position += copy
                        copy
                    }
                },
                readByte = { if (position >= header.size) -1 else header[position++].toInt() and 0xff },
            )
        }

        assertEquals(AUDIO_TOO_LARGE_MESSAGE, exception.message)
        assertEquals(header.size, position)
    }

    fun rejectsUnsignedRiffLengthsWithoutOverflow() {
        val exception = assertInvalid(buildRiffHeader(0xffff_ffffL))

        assertEquals(AUDIO_TOO_LARGE_MESSAGE, exception.message)
    }

    fun includesUnknownChunksInTotalFileBound() {
        val knownChunks = buildFormatChunk() + buildDataChunk(shortArrayOf(1))
        val unknownHeader = encodeAscii("JUNK") + encodeU32(AUDIO_MAX_FILE_BYTES.toLong())
        val file = buildRiffHeader(4L + knownChunks.size + 8 + AUDIO_MAX_FILE_BYTES) + knownChunks + unknownHeader

        assertEquals(AUDIO_TOO_LARGE_MESSAGE, assertInvalid(file).message)
    }

    fun rejectsEveryTruncatedInitialHeader() {
        val valid = buildWave(buildFormatChunk(), buildDataChunk(shortArrayOf(1)))
        for (length in 0 until 12) assertInvalid(valid.copyOf(length))
    }

    fun rejectsTruncatedAudioInsteadOfFillingMissingSamples() {
        val valid = buildWave(buildFormatChunk(), buildDataChunk(shortArrayOf(1, 2)))

        assertInvalid(valid.copyOf(valid.size - 1))
    }

    fun detectsTruncatedUnknownChunksInsteadOfTrustingSkip() {
        val valid = buildWave(buildFormatChunk(), buildDataChunk(shortArrayOf(1)), buildChunk("JUNK", byteArrayOf(1, 2, 3, 4)))

        assertInvalid(valid.copyOf(valid.size - 1))
    }

    fun rejectsOddChunkWithoutItsPaddingByte() {
        assertInvalid(buildWave(buildFormatChunk(), buildDataChunk(shortArrayOf(1)), encodeAscii("JUNK") + encodeU32(1) + byteArrayOf(2)))
    }

    fun rejectsTruncatedChunkHeaderInsideDeclaredContainer() {
        assertInvalid(buildWave(buildFormatChunk(), buildDataChunk(shortArrayOf(1)), byteArrayOf(1, 2)))
    }

    fun rejectsInvalidSignaturesAndContainerSizes() {
        val valid = buildWave(buildFormatChunk(), buildDataChunk(shortArrayOf(1)))
        for ((offset, id) in listOf(0 to "RIFX", 0 to "RF64", 8 to "AIFF")) {
            assertInvalid(valid.copyOf().apply { encodeAscii(id).copyInto(this, offset) })
        }
        assertInvalid(buildRiffHeader(3))
    }

    fun rejectsCompressedExtensibleStereoAndOtherBitDepths() {
        for (unsupported in listOf(
            buildFormatChunk(tag = 3),
            buildFormatChunk(tag = 0xfffe),
            buildFormatChunk(channels = 2),
            buildFormatChunk(bits = 8),
            buildFormatChunk(bits = 24),
        )) {
            assertTrue(assertInvalid(buildWave(unsupported, buildDataChunk(shortArrayOf(1)))).message.orEmpty().contains("모노"))
        }
    }

    fun rejectsInvalidSampleRatesByteRatesAndBlockAlignment() {
        for (malformed in listOf(
            buildFormatChunk(rate = 0),
            buildFormatChunk(rate = 0x8000_0000L, byteRate = 0),
            buildFormatChunk(byteRate = 95_999),
            buildFormatChunk(blockAlign = 1),
            buildFormatChunk(blockAlign = 4),
        )) {
            assertInvalid(buildWave(malformed, buildDataChunk(shortArrayOf(1))))
        }
    }

    fun rejectsOversizedSampleRatesEvenWithConsistentPcmHeader() {
        for (rate in longArrayOf(PCM_MAX_SAMPLE_RATE + 1L, Int.MAX_VALUE.toLong())) {
            val exception = assertInvalid(buildWave(buildFormatChunk(rate = rate), buildDataChunk(shortArrayOf(1))))

            assertTrue(exception.message.orEmpty().contains("192 kHz"))
        }
    }

    fun requiresBothFormatAndAudioChunks() {
        assertInvalid(buildWave(buildFormatChunk()))
        assertInvalid(buildWave(buildDataChunk(shortArrayOf(1))))
        assertInvalid(buildWave(buildChunk("JUNK", byteArrayOf())))
    }

    fun rejectsDuplicateFormatAndAudioChunks() {
        assertInvalid(buildWave(buildFormatChunk(), buildFormatChunk(), buildDataChunk(shortArrayOf(1))))
        assertInvalid(buildWave(buildFormatChunk(), buildDataChunk(shortArrayOf(1)), buildDataChunk(shortArrayOf(2))))
    }

    fun rejectsEmptyAndIncompletePcmSamples() {
        assertInvalid(buildWave(buildFormatChunk(), buildChunk("data", byteArrayOf())))
        assertInvalid(buildWave(buildFormatChunk(), buildChunk("data", byteArrayOf(1))))
    }

    fun rejectsTruncatedBaseAndExtensionFormatInformation() {
        for (length in listOf(0, 15, 17)) {
            assertInvalid(buildWave(buildChunk("fmt ", ByteArray(length)), buildDataChunk(shortArrayOf(1))))
        }
        val extensionMismatch = buildFormatPayload() + encodeU16(2)
        assertInvalid(buildWave(buildChunk("fmt ", extensionMismatch), buildDataChunk(shortArrayOf(1))))
    }

    fun rejectsChunkExtendingOutsideRiffContainer() {
        val oversizedDataHeader = encodeAscii("data") + encodeU32(0xffff_ffffL)

        assertInvalid(buildWave(buildFormatChunk(), oversizedDataHeader))
    }

    fun rejectsBytesOutsideDeclaredContainer() {
        assertInvalid(buildWave(buildFormatChunk(), buildDataChunk(shortArrayOf(1))) + byteArrayOf(2))
    }

    fun handlesShortReadsAndStreamsReturningZeroWithoutHanging() {
        val bytes = buildWave(buildFormatChunk(), buildDataChunk(shortArrayOf(Short.MIN_VALUE, -257, 0, 257, Short.MAX_VALUE)))
        var offset = 0
        var returnZero = true
        val clip = readWavPcm16(
            read = { buffer, start, length ->
                if (offset >= bytes.size) {
                    -1
                } else if (returnZero) {
                    returnZero = false
                    0
                } else {
                    returnZero = true
                    val copy = minOf(length, 3, bytes.size - offset)
                    bytes.copyInto(buffer, start, offset, offset + copy)
                    offset += copy
                    copy
                }
            },
            readByte = { if (offset >= bytes.size) -1 else bytes[offset++].toInt() and 0xff },
        )

        assertContentEquals(shortArrayOf(Short.MIN_VALUE, -257, 0, 257, Short.MAX_VALUE), clip.samples)
    }

    fun decodesSamplesCorrectlyAcrossTheStreamingBufferBoundary() {
        val samples = ShortArray(4_103) { (it * 91 - 20_000).toShort() }

        assertContentEquals(samples, readWavPcm16(buildWave(buildFormatChunk(), buildDataChunk(samples))).samples)
    }

    private fun assertInvalid(bytes: ByteArray): IllegalArgumentException =
        assertFailsWith<IllegalArgumentException> { readWavPcm16(bytes) }

    internal fun buildWave(vararg chunks: ByteArray): ByteArray {
        val total = chunks.sumOf { it.size }
        val body = ByteArray(total)
        var offset = 0
        for (chunk in chunks) {
            chunk.copyInto(body, offset)
            offset += chunk.size
        }
        return buildRiffHeader(4L + body.size) + body
    }

    internal fun buildRiffHeader(size: Long): ByteArray = encodeAscii("RIFF") + encodeU32(size) + encodeAscii("WAVE")

    internal fun buildChunk(id: String, bytes: ByteArray): ByteArray =
        encodeAscii(id) + encodeU32(bytes.size.toLong()) + bytes + if (bytes.size % 2 == 1) byteArrayOf(0) else byteArrayOf()

    internal fun buildDataChunk(samples: ShortArray): ByteArray {
        val raw = ByteArray(samples.size * Short.SIZE_BYTES)
        for (index in samples.indices) {
            val value = samples[index].toInt()
            raw[index * 2] = value.toByte()
            raw[index * 2 + 1] = (value shr 8).toByte()
        }
        return buildChunk("data", raw)
    }

    internal fun buildFormatChunk(
        rate: Number = 48_000,
        tag: Int = 1,
        channels: Int = 1,
        bits: Int = 16,
        byteRate: Number = rate.toLong() * 2,
        blockAlign: Int = 2,
        extension: ByteArray? = null,
    ): ByteArray = buildChunk(
        "fmt ",
        buildFormatPayload(rate, tag, channels, bits, byteRate, blockAlign) +
            (extension?.let { encodeU16(it.size) + it } ?: byteArrayOf()),
    )

    private fun buildFormatPayload(
        rate: Number = 48_000,
        tag: Int = 1,
        channels: Int = 1,
        bits: Int = 16,
        byteRate: Number = rate.toLong() * 2,
        blockAlign: Int = 2,
    ): ByteArray = encodeU16(tag) + encodeU16(channels) + encodeU32(rate.toLong()) + encodeU32(byteRate.toLong()) +
        encodeU16(blockAlign) + encodeU16(bits)

    private fun encodeAscii(value: String): ByteArray = value.encodeToByteArray()

    private fun encodeU16(value: Int): ByteArray = byteArrayOf(value.toByte(), (value ushr 8).toByte())

    private fun encodeU32(value: Long): ByteArray = ByteArray(4) { index -> (value ushr (index * 8)).toByte() }
}
