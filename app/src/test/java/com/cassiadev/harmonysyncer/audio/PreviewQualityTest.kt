package com.cassiadev.harmonysyncer.audio

import com.cassiadev.harmonysyncer.tests.PreviewQualitySuite
import org.junit.Test

class PreviewQualityTest {
    @Test fun `start offsets land on the rounded frame at every millisecond`() =
        PreviewQualitySuite.startOffsetsLandOnTheRoundedFrameAtEveryMillisecond()

    @Test fun `resampled lengths stay within half a frame of the exact length`() =
        PreviewQualitySuite.resampledLengthsStayWithinHalfAFrameOfTheExactLength()

    @Test fun `two full scale voices at one rate survive the mix unchanged`() =
        PreviewQualitySuite.twoFullScaleVoicesAtOneRateSurviveTheMixUnchanged()

    @Test fun `tones keep their level through resampling`() =
        PreviewQualitySuite.tonesKeepTheirLevelThroughResampling()

    @Test fun `a sixty second tone keeps its timing`() =
        PreviewQualitySuite.sixtySecondToneKeepsItsTiming()

    @Test fun `overshoot shows up against the unclipped reference`() =
        PreviewQualitySuite.overshootShowsUpAgainstTheUnclippedReference()
}
