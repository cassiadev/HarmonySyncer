package com.cassiadev.harmonysyncer.audio

import com.cassiadev.harmonysyncer.tests.PreviewClickAlignmentSuite
import org.junit.Test

class PreviewClickAlignmentTest {
    @Test fun `thirty second clips keep start and end clicks on the same output sample`() =
        PreviewClickAlignmentSuite.thirtySecondClipsKeepStartAndEndClicksOnTheSameOutputSample()

    @Test fun `thirty second clips stay aligned when a preview reuses normalized clips`() =
        PreviewClickAlignmentSuite.thirtySecondClipsStayAlignedWhenAPreviewReusesNormalizedClips()
}
