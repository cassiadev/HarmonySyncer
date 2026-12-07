package com.cassiadev.harmonysyncer.audio

import com.cassiadev.harmonysyncer.tests.AlignedTracksSuite
import org.junit.Test

class AlignedTracksTest {
    @Test fun `equal sample contents and offsets have equal values and hashes`() =
        AlignedTracksSuite.equalSampleContentsAndOffsetsHaveEqualValuesAndHashes()

    @Test fun `a change to either track or either offset makes results unequal`() =
        AlignedTracksSuite.changeToEitherTrackOrEitherOffsetMakesResultsUnequal()

    @Test fun `preserves data class equality and hash consistency for NaN offsets`() =
        AlignedTracksSuite.preservesDataClassEqualityAndHashConsistencyForNaNOffsets()

    @Test fun `preserves data class distinction between positive and negative zero offsets`() =
        AlignedTracksSuite.preservesDataClassDistinctionBetweenPositiveAndNegativeZeroOffsets()
}
