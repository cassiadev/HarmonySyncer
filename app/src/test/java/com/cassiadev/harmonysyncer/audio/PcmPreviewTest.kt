package com.cassiadev.harmonysyncer.audio

import com.cassiadev.harmonysyncer.tests.PcmPreviewSuite
import org.junit.Test

class PcmPreviewTest {
    @Test fun `positive offset delays B with silence and preserves both ends`() =
        PcmPreviewSuite.positiveOffsetDelaysBWithSilenceAndPreservesBothEnds()

    @Test fun `negative offset delays A so B starts earlier without discarding samples`() =
        PcmPreviewSuite.negativeOffsetDelaysASoBStartsEarlierWithoutDiscardingSamples()

    @Test fun `zero offset matches the existing mixer and preserves its rounding`() =
        PcmPreviewSuite.zeroOffsetMatchesTheExistingMixerAndPreservesItsRounding()

    @Test fun `milliseconds use the clip sample rate and nearest-frame rounding`() =
        PcmPreviewSuite.millisecondsUseTheClipSampleRateAndNearestFrameRounding()

    @Test fun `one millisecond is forty eight frames at 48 kHz`() =
        PcmPreviewSuite.oneMillisecondIsFortyEightFramesAt48kHz()

    @Test fun `volumes apply independently with existing half gain headroom`() =
        PcmPreviewSuite.volumesApplyIndependentlyWithExistingHalfGainHeadroom()

    @Test fun `rendering and preparing do not modify or reuse the source buffers`() =
        PcmPreviewSuite.renderingAndPreparingDoNotModifyOrReuseTheSourceBuffers()

    @Test fun `rejects empty clips and nonpositive rates`() =
        PcmPreviewSuite.rejectsEmptyClipsAndNonpositiveRates()

    @Test fun `rejects unsupported rates before offset allocation or onset alignment`() =
        PcmPreviewSuite.rejectsUnsupportedRatesBeforeOffsetAllocationOrOnsetAlignment()

    @Test fun `accepts the maximum supported sample rate`() =
        PcmPreviewSuite.acceptsTheMaximumSupportedSampleRate()

    @Test fun `rejects invalid volumes on either track`() =
        PcmPreviewSuite.rejectsInvalidVolumesOnEitherTrack()

    @Test fun `accepts the offset limits and rejects offsets outside them`() =
        PcmPreviewSuite.acceptsTheOffsetLimitsAndRejectsOffsetsOutsideThem()

    @Test fun `supplied onset correction happens before the manual adjustment exactly once`() =
        PcmPreviewSuite.suppliedOnsetCorrectionHappensBeforeTheManualAdjustmentExactlyOnce()

    @Test fun `default zero onsets retain the original leading silence`() =
        PcmPreviewSuite.defaultZeroOnsetsRetainTheOriginalLeadingSilence()

    @Test fun `different rates preserve duration pitch and source samples when mixed`() =
        PcmPreviewSuite.differentRatesPreserveDurationPitchAndSourceSamplesWhenMixed()

    @Test fun `different rates apply volumes and offset at the shared rate`() =
        PcmPreviewSuite.differentRatesApplyVolumesAndOffsetAtTheSharedRate()

    @Test fun `onsets are measured in each original rate before resampling`() =
        PcmPreviewSuite.onsetsAreMeasuredInEachOriginalRateBeforeResampling()

    @Test fun `different rates still reject onsets outside original clips`() =
        PcmPreviewSuite.differentRatesStillRejectOnsetsOutsideOriginalClips()

    @Test fun `prepare rejects onsets outside either clip`() =
        PcmPreviewSuite.prepareRejectsOnsetsOutsideEitherClip()

    @Test fun `render pads only the delayed track while prepare first pads both to equal length`() =
        PcmPreviewSuite.renderPadsOnlyTheDelayedTrackWhilePrepareFirstPadsBothToEqualLength()

    @Test fun `different rates are validated before either clip is resampled`() =
        PcmPreviewSuite.differentRatesAreValidatedBeforeEitherClipIsResampled()

    @Test fun `a stop request ends mixing without waiting for the whole mix`() =
        PcmPreviewSuite.stopRequestEndsMixingWithoutWaitingForTheWholeMix()

    @Test fun `previews from normalized clips equal previews from the original clips`() =
        PcmPreviewSuite.previewsFromNormalizedClipsEqualPreviewsFromTheOriginalClips()

    @Test fun `normalizing rejects invalid rates before resampling`() =
        PcmPreviewSuite.normalizingRejectsInvalidRatesBeforeResampling()
}
