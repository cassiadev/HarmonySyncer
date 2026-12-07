package com.cassiadev.harmonysyncer.tests

import com.cassiadev.harmonysyncer.audio.LoadedAudioFile
import com.cassiadev.harmonysyncer.audio.MixSettings
import com.cassiadev.harmonysyncer.audio.preparePreview
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.runBlocking

/** Verifies both platforms load the same bundled sample pair and mix it to the exact same SHA-256 digest. */
class BundledSampleContract(
    private val loadSamplePair: suspend () -> Pair<LoadedAudioFile, LoadedAudioFile>,
) {
    val tests: List<NamedTest> = listOf(
        NamedTest("bundledPairPlaysThroughTheAppMixPathWithThePinnedDigest", ::bundledPairPlaysThroughTheAppMixPathWithThePinnedDigest),
    )

    fun bundledPairPlaysThroughTheAppMixPathWithThePinnedDigest() = runBlocking {
        val (a, b) = loadSamplePair()
        val mixed = preparePreview(a.clip, b.clip, MixSettings())

        assertEquals("Locus iste · 소프라노", a.name)
        assertEquals("Locus iste · 알토", b.name)
        assertEquals(48_000, a.clip.sampleRate)
        assertEquals(48_000, b.clip.sampleRate)
        assertEquals(384_000, a.clip.samples.size)
        assertEquals(384_000, b.clip.samples.size)
        assertFalse(a.clip.samples.contentEquals(b.clip.samples))
        assertEquals(48_000, mixed.sampleRate)
        assertEquals(384_000, mixed.samples.size)

        val pcmBytes = ByteArray(mixed.samples.size * Short.SIZE_BYTES)
        for (index in mixed.samples.indices) {
            val sample = mixed.samples[index].toInt()
            pcmBytes[index * 2] = sample.toByte()
            pcmBytes[index * 2 + 1] = (sample shr 8).toByte()
        }
        assertEquals(PINNED_MIX_SHA256, computeSha256Hex(pcmBytes))
    }

    private companion object {
        const val PINNED_MIX_SHA256 = "ccde988c3668069d82acd48c525c33e4b58febcefde86a4e7f67843824186a98"
    }
}

private val SHA256_K = intArrayOf(
    0x428a2f98, 0x71374491, 0xb5c0fbcf.toInt(), 0xe9b5dba5.toInt(), 0x3956c25b, 0x59f111f1, 0x923f82a4.toInt(), 0xab1c5ed5.toInt(),
    0xd807aa98.toInt(), 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe.toInt(), 0x9bdc06a7.toInt(), 0xc19bf174.toInt(),
    0xe49b69c1.toInt(), 0xefbe4786.toInt(), 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
    0x983e5152.toInt(), 0xa831c66d.toInt(), 0xb00327c8.toInt(), 0xbf597fc7.toInt(), 0xc6e00bf3.toInt(), 0xd5a79147.toInt(), 0x06ca6351, 0x14292967,
    0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e.toInt(), 0x92722c85.toInt(),
    0xa2bfe8a1.toInt(), 0xa81a664b.toInt(), 0xc24b8b70.toInt(), 0xc76c51a3.toInt(), 0xd192e819.toInt(), 0xd6990624.toInt(), 0xf40e3585.toInt(), 0x106aa070,
    0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
    0x748f82ee, 0x78a5636f, 0x84c87814.toInt(), 0x8cc70208.toInt(), 0x90befffa.toInt(), 0xa4506ceb.toInt(), 0xbef9a3f7.toInt(), 0xc67178f2.toInt(),
)

internal fun computeSha256Hex(input: ByteArray): String {
    var h0 = 0x6a09e667
    var h1 = 0xbb67ae85.toInt()
    var h2 = 0x3c6ef372
    var h3 = 0xa54ff53a.toInt()
    var h4 = 0x510e527f
    var h5 = 0x9b05688c.toInt()
    var h6 = 0x1f83d9ab
    var h7 = 0x5be0cd19

    val bitLength = input.size.toLong() * 8L
    val paddedLength = ((input.size + 9 + 63) / 64) * 64
    val w = IntArray(64)
    val block = ByteArray(64)

    var blockStart = 0
    while (blockStart < paddedLength) {
        block.fill(0)
        if (blockStart < input.size) {
            val copy = minOf(64, input.size - blockStart)
            input.copyInto(block, 0, blockStart, blockStart + copy)
        }
        if (input.size in blockStart until blockStart + 64) {
            block[input.size - blockStart] = 0x80.toByte()
        }
        if (blockStart + 64 == paddedLength) {
            for (index in 0 until 8) {
                block[56 + index] = (bitLength ushr (56 - index * 8)).toByte()
            }
        }
        for (index in 0 until 16) {
            val o = index * 4
            w[index] = ((block[o].toInt() and 0xff) shl 24) or
                ((block[o + 1].toInt() and 0xff) shl 16) or
                ((block[o + 2].toInt() and 0xff) shl 8) or
                (block[o + 3].toInt() and 0xff)
        }
        for (index in 16 until 64) {
            val s0 = w[index - 15].rotateRight(7) xor w[index - 15].rotateRight(18) xor (w[index - 15] ushr 3)
            val s1 = w[index - 2].rotateRight(17) xor w[index - 2].rotateRight(19) xor (w[index - 2] ushr 10)
            w[index] = w[index - 16] + s0 + w[index - 7] + s1
        }

        var a = h0
        var b = h1
        var c = h2
        var d = h3
        var e = h4
        var f = h5
        var g = h6
        var h = h7

        for (index in 0 until 64) {
            val s1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
            val ch = (e and f) xor (e.inv() and g)
            val temp1 = h + s1 + ch + SHA256_K[index] + w[index]
            val s0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
            val maj = (a and b) xor (a and c) xor (b and c)
            val temp2 = s0 + maj

            h = g
            g = f
            f = e
            e = d + temp1
            d = c
            c = b
            b = a
            a = temp1 + temp2
        }

        h0 += a
        h1 += b
        h2 += c
        h3 += d
        h4 += e
        h5 += f
        h6 += g
        h7 += h
        blockStart += 64
    }

    val hex = "0123456789abcdef"
    return buildString(64) {
        for (word in intArrayOf(h0, h1, h2, h3, h4, h5, h6, h7)) {
            for (shift in 28 downTo 0 step 4) {
                append(hex[(word ushr shift) and 0xf])
            }
        }
    }
}
