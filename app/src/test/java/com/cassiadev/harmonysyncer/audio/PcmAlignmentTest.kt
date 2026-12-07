package com.cassiadev.harmonysyncer.audio

import com.cassiadev.harmonysyncer.tests.PcmAlignmentSuite
import org.junit.Test

class PcmAlignmentTest {
    @Test fun `aligns tracks whose onsets differ by 20 milliseconds`() =
        PcmAlignmentSuite.alignsTracksWhoseOnsetsDifferBy20Milliseconds()

    @Test fun `reports a negative offset when B starts before A`() =
        PcmAlignmentSuite.reportsNegativeOffsetWhenBStartsBeforeA()

    @Test fun `trims equal onsets and returns zero offset`() =
        PcmAlignmentSuite.trimsEqualOnsetsAndReturnsZeroOffset()

    @Test fun `pads A with silence when its remaining samples end first`() =
        PcmAlignmentSuite.padsAWithSilenceWhenItsRemainingSamplesEndFirst()

    @Test fun `pads B based on remaining length even when its original track is longer`() =
        PcmAlignmentSuite.padsBBasedOnRemainingLengthEvenWhenItsOriginalTrackIsLonger()

    @Test fun `accepts onsets at the last sample`() = PcmAlignmentSuite.acceptsOnsetsAtTheLastSample()
    @Test fun `preserves fractional milliseconds at other sample rates`() =
        PcmAlignmentSuite.preservesFractionalMillisecondsAtOtherSampleRates()

    @Test fun `does not modify or share storage with input arrays`() =
        PcmAlignmentSuite.doesNotModifyOrShareStorageWithInputArrays()

    @Test fun `rejects negative and out of bounds onset A`() = PcmAlignmentSuite.rejectsNegativeAndOutOfBoundsOnsetA()
    @Test fun `rejects negative and out of bounds onset B`() = PcmAlignmentSuite.rejectsNegativeAndOutOfBoundsOnsetB()
    @Test fun `rejects empty tracks because they cannot have an onset`() =
        PcmAlignmentSuite.rejectsEmptyTracksBecauseTheyCannotHaveAnOnset()

    @Test fun `rejects zero and negative sample rates`() = PcmAlignmentSuite.rejectsZeroAndNegativeSampleRates()
}
