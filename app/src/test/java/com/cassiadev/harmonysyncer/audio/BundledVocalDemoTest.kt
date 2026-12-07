package com.cassiadev.harmonysyncer.audio

import com.cassiadev.harmonysyncer.tests.BundledSampleContract
import java.io.InputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class BundledVocalDemoTest {
    private val shared = BundledSampleContract { BundledVocalDemo.loadSamplePair(::openAsset) }

    @Test
    fun `bundled voices share a musical reference`() {
        val aligned = BundledVocalDemo.loadAligned(::openAsset)

        assertEquals(48_000, BundledVocalDemo.SAMPLE_RATE)
        assertEquals(384_000, aligned.trackA.size)
        assertEquals(384_000, aligned.trackB.size)
        assertEquals(0, aligned.originalOffsetFrames)
        assertEquals(0.0, aligned.originalOffsetMs, 0.0)
        assertFalse(aligned.trackA.contentEquals(aligned.trackB))
    }

    @Test
    fun `bundled pair plays through the app mix path with the pinned digest`() =
        shared.bundledPairPlaysThroughTheAppMixPathWithThePinnedDigest()

    private fun openAsset(path: String): InputStream = checkNotNull(
        javaClass.classLoader!!.getResourceAsStream(path),
    ) { "Missing bundled vocal asset: $path" }
}
