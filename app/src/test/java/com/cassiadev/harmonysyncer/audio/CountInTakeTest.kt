package com.cassiadev.harmonysyncer.audio

import com.cassiadev.harmonysyncer.tests.CountInTakeSuite
import org.junit.Test

class CountInTakeTest {
    @Test fun `without clicks the count-in starts one lead after the stamp`() =
        CountInTakeSuite.withoutClicksTheCountInStartsOneLeadAfterTheStamp()

    @Test fun `clicks are armed only after the capture stamp`() =
        CountInTakeSuite.clicksAreArmedOnlyAfterTheCaptureStamp()

    @Test fun `a failing click track falls back to the lead`() =
        CountInTakeSuite.failingClickTrackFallsBackToTheLead()

    @Test fun `a failing take still stops the clicks`() =
        CountInTakeSuite.failingTakeStillStopsTheClicks()

    @Test fun `a take that ends before the count-in keeps no first frame`() =
        CountInTakeSuite.takeThatEndsBeforeTheCountInKeepsNoFirstFrame()
}
