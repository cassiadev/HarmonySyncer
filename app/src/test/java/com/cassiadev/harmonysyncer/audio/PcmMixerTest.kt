package com.cassiadev.harmonysyncer.audio

import com.cassiadev.harmonysyncer.tests.PcmMixerSuite
import org.junit.Test

class PcmMixerTest {
    @Test fun `mixes two tracks with equal gain`() = PcmMixerSuite.mixesTwoTracksWithEqualGain()
    @Test fun `pads the shorter B track with silence`() = PcmMixerSuite.padsShorterBTrackWithSilence()
    @Test fun `pads the shorter A track with silence`() = PcmMixerSuite.padsShorterATrackWithSilence()
    @Test fun `default gains preserve identical samples at pcm16 limits`() =
        PcmMixerSuite.defaultGainsPreserveIdenticalSamplesAtPcm16Limits()

    @Test fun `saturates high gain samples to pcm16 limits without wraparound`() =
        PcmMixerSuite.saturatesHighGainSamplesToPcm16LimitsWithoutWraparound()

    @Test fun `applies each custom gain to its own track`() = PcmMixerSuite.appliesEachCustomGainToItsOwnTrack()
    @Test fun `rounds fractional samples with ties toward positive infinity`() =
        PcmMixerSuite.roundsFractionalSamplesWithTiesTowardPositiveInfinity()

    @Test fun `zero gain mutes the corresponding track`() = PcmMixerSuite.zeroGainMutesTheCorrespondingTrack()
    @Test fun `handles one or both inputs being empty`() = PcmMixerSuite.handlesOneOrBothInputsBeingEmpty()
    @Test fun `does not modify or share storage with input arrays`() =
        PcmMixerSuite.doesNotModifyOrShareStorageWithInputArrays()

    @Test fun `rejects negative and non-finite gains for either track`() =
        PcmMixerSuite.rejectsNegativeAndNonFiniteGainsForEitherTrack()

    @Test fun `large finite gains do not overflow before samples are combined`() =
        PcmMixerSuite.largeFiniteGainsDoNotOverflowBeforeSamplesAreCombined()
}
