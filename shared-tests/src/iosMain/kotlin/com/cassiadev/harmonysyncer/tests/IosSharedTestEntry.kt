package com.cassiadev.harmonysyncer.tests

/** Runs every case in [tests] and returns null on success or a combined failure report for XCTest. */
internal fun runSuiteForIos(suiteName: String, tests: List<NamedTest>): String? {
    val failures = mutableListOf<String>()
    for (test in tests) {
        val failure = runCatching { test.run() }.exceptionOrNull()
        if (failure != null) {
            failures += "[$suiteName.${test.name}] ${failure::class.simpleName}: ${failure.message}\n${failure.stackTraceToString()}"
        }
    }
    if (failures.isEmpty()) {
        println("SharedTests [$suiteName]: ${tests.size} passed")
        return null
    }
    return "${failures.size}/${tests.size} failed in $suiteName:\n\n" + failures.joinToString("\n\n")
}

fun runAudioPreviewScreenSuiteForIos(): String? = runSuiteForIos("AudioPreviewScreenSuite", AudioPreviewScreenSuite.tests)
fun runAudioPreviewSessionSuiteForIos(): String? = runSuiteForIos("AudioPreviewSessionSuite", AudioPreviewSessionSuite.tests)
fun runAlignedTracksSuiteForIos(): String? = runSuiteForIos("AlignedTracksSuite", AlignedTracksSuite.tests)
fun runClickScheduleSuiteForIos(): String? = runSuiteForIos("ClickScheduleSuite", ClickScheduleSuite.tests)
fun runClickTrackSuiteForIos(): String? = runSuiteForIos("ClickTrackSuite", ClickTrackSuite.tests)
fun runCountInTakeSuiteForIos(): String? = runSuiteForIos("CountInTakeSuite", CountInTakeSuite.tests)
fun runPcmAlignmentAndMixingSuiteForIos(): String? = runSuiteForIos("PcmAlignmentAndMixingSuite", PcmAlignmentAndMixingSuite.tests)
fun runPcmAlignmentSuiteForIos(): String? = runSuiteForIos("PcmAlignmentSuite", PcmAlignmentSuite.tests)
fun runPcmMixerSuiteForIos(): String? = runSuiteForIos("PcmMixerSuite", PcmMixerSuite.tests)
fun runPcmPreviewSuiteForIos(): String? = runSuiteForIos("PcmPreviewSuite", PcmPreviewSuite.tests)
fun runPreviewClickAlignmentSuiteForIos(): String? = runSuiteForIos("PreviewClickAlignmentSuite", PreviewClickAlignmentSuite.tests)
fun runPreviewLongFileSuiteForIos(): String? = runSuiteForIos("PreviewLongFileSuite", PreviewLongFileSuite.tests)
fun runPreviewQualitySuiteForIos(): String? = runSuiteForIos("PreviewQualitySuite", PreviewQualitySuite.tests)
fun runTakeLoopSuiteForIos(): String? = runSuiteForIos("TakeLoopSuite", TakeLoopSuite.tests)
fun runThemeContrastSuiteForIos(): String? = runSuiteForIos("ThemeContrastSuite", ThemeContrastSuite.tests)
fun runWavPcmParserSuiteForIos(): String? = runSuiteForIos("WavPcmParserSuite", WavPcmParserSuite.tests)
fun runWavPcmWriterSuiteForIos(): String? = runSuiteForIos("WavPcmWriterSuite", WavPcmWriterSuite.tests)
fun runM4aImportContractForIos(): String? = runSuiteForIos("M4aImportContract", IosPlatformSuites.m4aImportTests)
fun runMetronomeSettingsContractForIos(): String? = runSuiteForIos("MetronomeSettingsContract", IosPlatformSuites.metronomeSettingsTests)
fun runBundledSampleContractForIos(): String? = runSuiteForIos("BundledSampleContract", IosPlatformSuites.bundledSampleTests)
fun runRecordingStorageContractForIos(): String? = runSuiteForIos("RecordingStorageContract", IosPlatformSuites.recordingStorageTests)
fun runCaptureRingSuiteForIos(): String? = runSuiteForIos("IosCaptureRingSuite", IosPlatformSuites.captureRingTests)
