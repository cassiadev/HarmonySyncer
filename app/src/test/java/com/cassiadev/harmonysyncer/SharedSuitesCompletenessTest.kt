package com.cassiadev.harmonysyncer

import com.cassiadev.harmonysyncer.audio.AlignedTracksTest
import com.cassiadev.harmonysyncer.audio.AudioPreviewControllerTest
import com.cassiadev.harmonysyncer.audio.BundledVocalDemoTest
import com.cassiadev.harmonysyncer.audio.ClickScheduleTest
import com.cassiadev.harmonysyncer.audio.ClickTrackTest
import com.cassiadev.harmonysyncer.audio.CountInTakeTest
import com.cassiadev.harmonysyncer.audio.MetronomeSettings
import com.cassiadev.harmonysyncer.audio.PcmAlignmentAndMixingTest
import com.cassiadev.harmonysyncer.audio.PcmAlignmentTest
import com.cassiadev.harmonysyncer.audio.PcmMixerTest
import com.cassiadev.harmonysyncer.audio.PcmPreviewTest
import com.cassiadev.harmonysyncer.audio.PreviewClickAlignmentTest
import com.cassiadev.harmonysyncer.audio.PreviewLongFileTest
import com.cassiadev.harmonysyncer.audio.PreviewQualityTest
import com.cassiadev.harmonysyncer.audio.RecordingDraftsTest
import com.cassiadev.harmonysyncer.audio.TakeLoopTest
import com.cassiadev.harmonysyncer.audio.WavPcmReaderTest
import com.cassiadev.harmonysyncer.audio.WavPcmWriterTest
import com.cassiadev.harmonysyncer.tests.AlignedTracksSuite
import com.cassiadev.harmonysyncer.tests.AudioPreviewScreenSuite
import com.cassiadev.harmonysyncer.tests.AudioPreviewSessionSuite
import com.cassiadev.harmonysyncer.tests.BundledSampleContract
import com.cassiadev.harmonysyncer.tests.ClickScheduleSuite
import com.cassiadev.harmonysyncer.tests.ClickTrackSuite
import com.cassiadev.harmonysyncer.tests.CountInTakeSuite
import com.cassiadev.harmonysyncer.tests.FixtureFile
import com.cassiadev.harmonysyncer.tests.M4aImportContract
import com.cassiadev.harmonysyncer.tests.M4aImportTestAdapter
import com.cassiadev.harmonysyncer.tests.MetronomeSettingsContract
import com.cassiadev.harmonysyncer.tests.MetronomeSettingsTestAdapter
import com.cassiadev.harmonysyncer.tests.NamedTest
import com.cassiadev.harmonysyncer.tests.PcmAlignmentAndMixingSuite
import com.cassiadev.harmonysyncer.tests.PcmAlignmentSuite
import com.cassiadev.harmonysyncer.tests.PcmMixerSuite
import com.cassiadev.harmonysyncer.tests.PcmPreviewSuite
import com.cassiadev.harmonysyncer.tests.PreviewClickAlignmentSuite
import com.cassiadev.harmonysyncer.tests.PreviewLongFileSuite
import com.cassiadev.harmonysyncer.tests.PreviewQualitySuite
import com.cassiadev.harmonysyncer.tests.RecordingStorageContract
import com.cassiadev.harmonysyncer.tests.RecordingStorageSandbox
import com.cassiadev.harmonysyncer.tests.RecordingStorageTestAdapter
import com.cassiadev.harmonysyncer.tests.TakeLoopSuite
import com.cassiadev.harmonysyncer.tests.ThemeContrastSuite
import com.cassiadev.harmonysyncer.tests.WavPcmParserSuite
import com.cassiadev.harmonysyncer.tests.WavPcmWriterSuite
import com.cassiadev.harmonysyncer.ui.theme.ThemeContrastTest
import java.lang.reflect.Modifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guards against Android/iOS drift by checking every shared suite's test list matches its declared test methods. */
class SharedSuitesCompletenessTest {
    private val noopM4aAdapter = object : M4aImportTestAdapter {
        override suspend fun withFixture(fixtureName: String, suffix: String, block: suspend (FixtureFile) -> Unit) = Unit
    }
    private val noopMetronomeAdapter = object : MetronomeSettingsTestAdapter {
        override fun clear() = Unit
        override fun save(settings: MetronomeSettings) = Unit
        override fun load(): MetronomeSettings = MetronomeSettings()
        override fun putRawInt(key: String, value: Int) = Unit
        override fun putRawBoolean(key: String, value: Boolean) = Unit
        override fun putRawString(key: String, value: String) = Unit
    }
    private val noopStorageAdapter = object : RecordingStorageTestAdapter {
        override suspend fun withSandbox(block: suspend (RecordingStorageSandbox) -> Unit) = Unit
    }

    @Test
    fun `every shared suite and contract registers all of its public test methods`() {
        val suites: List<Pair<Any, List<NamedTest>>> = listOf(
            AlignedTracksSuite to AlignedTracksSuite.tests,
            AudioPreviewScreenSuite to AudioPreviewScreenSuite.tests,
            AudioPreviewSessionSuite to AudioPreviewSessionSuite.tests,
            ClickScheduleSuite to ClickScheduleSuite.tests,
            ClickTrackSuite to ClickTrackSuite.tests,
            CountInTakeSuite to CountInTakeSuite.tests,
            PcmAlignmentAndMixingSuite to PcmAlignmentAndMixingSuite.tests,
            PcmAlignmentSuite to PcmAlignmentSuite.tests,
            PcmMixerSuite to PcmMixerSuite.tests,
            PcmPreviewSuite to PcmPreviewSuite.tests,
            PreviewClickAlignmentSuite to PreviewClickAlignmentSuite.tests,
            PreviewLongFileSuite to PreviewLongFileSuite.tests,
            PreviewQualitySuite to PreviewQualitySuite.tests,
            TakeLoopSuite to TakeLoopSuite.tests,
            ThemeContrastSuite to ThemeContrastSuite.tests,
            WavPcmParserSuite to WavPcmParserSuite.tests,
            WavPcmWriterSuite to WavPcmWriterSuite.tests,
            M4aImportContract(noopM4aAdapter).let { it to it.tests },
            MetronomeSettingsContract(noopMetronomeAdapter).let { it to it.tests },
            BundledSampleContract { error("unused") }.let { it to it.tests },
            RecordingStorageContract(noopStorageAdapter).let { it to it.tests },
        )

        for ((suite, registered) in suites) {
            val declared = suite.javaClass.declaredMethods
                .filter { method ->
                    Modifier.isPublic(method.modifiers) &&
                        !Modifier.isStatic(method.modifiers) &&
                        !method.isSynthetic &&
                        method.parameterCount == 0 &&
                        method.returnType == Void.TYPE &&
                        method.name != "getTests"
                }
                .map { it.name }
                .toSet()
            val registeredNames = registered.map { it.name }
            assertEquals(
                "${suite.javaClass.simpleName} has duplicate NamedTest entries",
                registeredNames.size,
                registeredNames.toSet().size,
            )
            assertEquals(
                "${suite.javaClass.simpleName} tests list drifted from declared test methods",
                declared,
                registeredNames.toSet(),
            )
        }
    }

    @Test
    fun `android unit test delegators cover at least every shared test in their suite`() {
        val pairs: List<Pair<Class<*>, List<NamedTest>>> = listOf(
            AlignedTracksTest::class.java to AlignedTracksSuite.tests,
            AudioPreviewControllerTest::class.java to AudioPreviewSessionSuite.tests,
            BundledVocalDemoTest::class.java to BundledSampleContract { error("unused") }.tests,
            ClickScheduleTest::class.java to ClickScheduleSuite.tests,
            ClickTrackTest::class.java to ClickTrackSuite.tests,
            CountInTakeTest::class.java to CountInTakeSuite.tests,
            PcmAlignmentAndMixingTest::class.java to PcmAlignmentAndMixingSuite.tests,
            PcmAlignmentTest::class.java to PcmAlignmentSuite.tests,
            PcmMixerTest::class.java to PcmMixerSuite.tests,
            PcmPreviewTest::class.java to PcmPreviewSuite.tests,
            PreviewClickAlignmentTest::class.java to PreviewClickAlignmentSuite.tests,
            PreviewLongFileTest::class.java to PreviewLongFileSuite.tests,
            PreviewQualityTest::class.java to PreviewQualitySuite.tests,
            RecordingDraftsTest::class.java to RecordingStorageContract(noopStorageAdapter).tests,
            TakeLoopTest::class.java to TakeLoopSuite.tests,
            ThemeContrastTest::class.java to ThemeContrastSuite.tests,
            WavPcmReaderTest::class.java to WavPcmParserSuite.tests,
            WavPcmWriterTest::class.java to WavPcmWriterSuite.tests,
        )

        for ((androidTestClass, sharedTests) in pairs) {
            val junitTestCount = androidTestClass.declaredMethods.count { it.isAnnotationPresent(Test::class.java) }
            assertTrue(
                "${androidTestClass.simpleName} has $junitTestCount @Test methods, fewer than ${sharedTests.size} shared tests",
                junitTestCount >= sharedTests.size,
            )
        }
    }
}
