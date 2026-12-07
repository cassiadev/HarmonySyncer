package com.cassiadev.harmonysyncer.audio

import android.media.AudioDeviceInfo
import com.cassiadev.harmonysyncer.tests.ClickTrackSuite
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClickTrackTest {
    @Test fun `clicks start exactly on their frames`() = ClickTrackSuite.clicksStartExactlyOnTheirFrames()
    @Test fun `chunked rendering equals one pass`() = ClickTrackSuite.chunkedRenderingEqualsOnePass()
    @Test fun `muted chunks are silent but keep the beat count`() = ClickTrackSuite.mutedChunksAreSilentButKeepTheBeatCount()
    @Test fun `an earlier first frame skips beats already passed`() = ClickTrackSuite.earlierFirstFrameSkipsBeatsAlreadyPassed()
    @Test fun `overlapping clicks keep both waveforms`() = ClickTrackSuite.overlappingClicksKeepBothWaveforms()
    @Test fun `a later first frame never repeats a beat`() = ClickTrackSuite.laterFirstFrameNeverRepeatsABeat()
    @Test fun `first click frame comes after written frames`() = ClickTrackSuite.firstClickFrameComesAfterWrittenFrames()
    @Test fun `click frame moves only past two milliseconds`() = ClickTrackSuite.clickFrameMovesOnlyPastTwoMilliseconds()
    @Test fun `a small difference keeps the grid and plays`() = ClickTrackSuite.smallDifferenceKeepsTheGridAndPlays()
    @Test fun `a jump goes quiet until two readings agree`() = ClickTrackSuite.jumpGoesQuietUntilTwoReadingsAgree()
    @Test fun `a route change goes quiet until two readings agree`() = ClickTrackSuite.routeChangeGoesQuietUntilTwoReadingsAgree()
    @Test fun `clicks come back after a second even if readings never agree`() = ClickTrackSuite.clicksComeBackAfterASecondEvenIfReadingsNeverAgree()
    @Test fun `clicks come back after a second without any reading`() = ClickTrackSuite.clicksComeBackAfterASecondWithoutAnyReading()

    @Test
    fun `recording clicks only on listed outputs`() {
        for (type in listOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_HEARING_AID,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        )) {
            assertTrue("type $type", allowsRecordingClick(type))
        }
        for (type in listOf(
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_HDMI,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            null,
        )) {
            assertFalse("type $type", allowsRecordingClick(type))
        }
    }
}
