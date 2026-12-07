package com.cassiadev.harmonysyncer.audio

import com.cassiadev.harmonysyncer.tests.ClickScheduleSuite
import org.junit.Test

class ClickScheduleTest {
    @Test fun `click frames stay within half a sample for an hour`() =
        ClickScheduleSuite.clickFramesStayWithinHalfASampleForAnHour()

    @Test fun `click intervals are the floor or ceiling of the ideal interval`() =
        ClickScheduleSuite.clickIntervalsAreTheFloorOrCeilingOfTheIdealInterval()

    @Test fun `ties round up`() = ClickScheduleSuite.tiesRoundUp()
    @Test fun `beat index`() = ClickScheduleSuite.beatIndex()
    @Test fun `frame and time convert both ways`() = ClickScheduleSuite.frameAndTimeConvertBothWays()
    @Test fun `tap tempo`() = ClickScheduleSuite.tapTempo()
    @Test fun `tap tempo averages the last four intervals`() = ClickScheduleSuite.tapTempoAveragesTheLastFourIntervals()
    @Test fun `timestamp wait`() = ClickScheduleSuite.timestampWait()
    @Test fun `recording uses the metronome by default`() = ClickScheduleSuite.recordingUsesTheMetronomeByDefault()
    @Test fun `settings reject values outside the range`() = ClickScheduleSuite.settingsRejectValuesOutsideTheRange()
}
