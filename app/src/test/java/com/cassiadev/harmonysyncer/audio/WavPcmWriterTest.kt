package com.cassiadev.harmonysyncer.audio

import com.cassiadev.harmonysyncer.tests.WavPcmWriterSuite
import org.junit.Test

class WavPcmWriterTest {
    @Test fun `round trips through the existing reader`() = WavPcmWriterSuite.roundTripsThroughTheExistingReader()
    @Test fun `header sizes match the sample count`() = WavPcmWriterSuite.headerSizesMatchTheSampleCount()
    @Test fun `rejects an empty clip`() = WavPcmWriterSuite.rejectsAnEmptyClip()
}
