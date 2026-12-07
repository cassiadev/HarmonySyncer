package com.cassiadev.harmonysyncer.audio

import com.cassiadev.harmonysyncer.tests.PcmAlignmentAndMixingSuite
import org.junit.Test

class PcmAlignmentAndMixingTest {
    @Test fun `aligns the sound start points and mixes both tracks to the end`() =
        PcmAlignmentAndMixingSuite.alignsSoundStartPointsAndMixesBothTracksToTheEnd()

    @Test fun `20ms delayed copy becomes identical after alignment and mixing`() =
        PcmAlignmentAndMixingSuite.delayedCopyBecomesIdenticalAfterAlignmentAndMixing()
}
