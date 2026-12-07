package com.cassiadev.harmonysyncer.tests

import com.cassiadev.harmonysyncer.audio.PcmClip
import com.cassiadev.harmonysyncer.audio.encodeWavPcm16
import com.cassiadev.harmonysyncer.audio.readWavPcm16
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

object WavPcmWriterSuite {
    val tests: List<NamedTest> = listOf(
        NamedTest("roundTripsThroughTheExistingReader", ::roundTripsThroughTheExistingReader),
        NamedTest("headerSizesMatchTheSampleCount", ::headerSizesMatchTheSampleCount),
        NamedTest("rejectsAnEmptyClip", ::rejectsAnEmptyClip),
    )

    fun roundTripsThroughTheExistingReader() {
        for (samples in listOf(
            shortArrayOf(7),
            shortArrayOf(1, -2, 3),
            shortArrayOf(Short.MIN_VALUE, 0, Short.MAX_VALUE),
        )) {
            val clip = readWavPcm16(encodeWavPcm16(PcmClip(samples, 44_100)))

            assertContentEquals(samples, clip.samples)
            assertEquals(44_100, clip.sampleRate)
        }
    }

    fun headerSizesMatchTheSampleCount() {
        val bytes = encodeWavPcm16(PcmClip(ShortArray(3), 48_000))

        assertEquals(44 + 6, bytes.size)
        assertEquals(36 + 6, decodeLittleEndianInt(bytes, 4))
        assertEquals(6, decodeLittleEndianInt(bytes, 40))
    }

    fun rejectsAnEmptyClip() {
        assertFailsWith<IllegalArgumentException> {
            encodeWavPcm16(PcmClip(ShortArray(0), 48_000))
        }
    }
}

internal fun decodeLittleEndianInt(bytes: ByteArray, offset: Int): Int =
    (bytes[offset].toInt() and 0xff) or
        ((bytes[offset + 1].toInt() and 0xff) shl 8) or
        ((bytes[offset + 2].toInt() and 0xff) shl 16) or
        ((bytes[offset + 3].toInt() and 0xff) shl 24)

internal fun decodeLittleEndianShort(bytes: ByteArray, offset: Int): Short =
    ((bytes[offset].toInt() and 0xff) or ((bytes[offset + 1].toInt() and 0xff) shl 8)).toShort()
