package com.cassiadev.harmonysyncer.audio

import com.cassiadev.harmonysyncer.tests.PreviewLongFileSuite
import org.junit.Test

class PreviewLongFileTest {
    @Test fun `same rate files keep every frame at full length and with the largest offset`() =
        PreviewLongFileSuite.sameRateFilesKeepEveryFrameAtFullLengthAndWithTheLargestOffset()

    @Test fun `resampled files keep a click on every second at full length`() =
        PreviewLongFileSuite.resampledFilesKeepAClickOnEverySecondAtFullLength()
}
