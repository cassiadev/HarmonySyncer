import HarmonySyncerSharedTests
import SwiftUI

@main
struct HarmonySyncerTestHostApp: App {
    var body: some Scene {
        WindowGroup {
            Color.clear
        }
    }
}

enum SharedTestBridge {
    static func runAudioPreviewScreenSuite() -> String? { IosSharedTestEntryKt.runAudioPreviewScreenSuiteForIos() }
    static func runAudioPreviewSessionSuite() -> String? { IosSharedTestEntryKt.runAudioPreviewSessionSuiteForIos() }
    static func runAlignedTracksSuite() -> String? { IosSharedTestEntryKt.runAlignedTracksSuiteForIos() }
    static func runClickScheduleSuite() -> String? { IosSharedTestEntryKt.runClickScheduleSuiteForIos() }
    static func runClickTrackSuite() -> String? { IosSharedTestEntryKt.runClickTrackSuiteForIos() }
    static func runCountInTakeSuite() -> String? { IosSharedTestEntryKt.runCountInTakeSuiteForIos() }
    static func runPcmAlignmentAndMixingSuite() -> String? { IosSharedTestEntryKt.runPcmAlignmentAndMixingSuiteForIos() }
    static func runPcmAlignmentSuite() -> String? { IosSharedTestEntryKt.runPcmAlignmentSuiteForIos() }
    static func runPcmMixerSuite() -> String? { IosSharedTestEntryKt.runPcmMixerSuiteForIos() }
    static func runPcmPreviewSuite() -> String? { IosSharedTestEntryKt.runPcmPreviewSuiteForIos() }
    static func runPreviewClickAlignmentSuite() -> String? { IosSharedTestEntryKt.runPreviewClickAlignmentSuiteForIos() }
    static func runPreviewLongFileSuite() -> String? { IosSharedTestEntryKt.runPreviewLongFileSuiteForIos() }
    static func runPreviewQualitySuite() -> String? { IosSharedTestEntryKt.runPreviewQualitySuiteForIos() }
    static func runTakeLoopSuite() -> String? { IosSharedTestEntryKt.runTakeLoopSuiteForIos() }
    static func runThemeContrastSuite() -> String? { IosSharedTestEntryKt.runThemeContrastSuiteForIos() }
    static func runWavPcmParserSuite() -> String? { IosSharedTestEntryKt.runWavPcmParserSuiteForIos() }
    static func runWavPcmWriterSuite() -> String? { IosSharedTestEntryKt.runWavPcmWriterSuiteForIos() }
    static func runM4aImportContract() -> String? { IosSharedTestEntryKt.runM4aImportContractForIos() }
    static func runMetronomeSettingsContract() -> String? { IosSharedTestEntryKt.runMetronomeSettingsContractForIos() }
    static func runBundledSampleContract() -> String? { IosSharedTestEntryKt.runBundledSampleContractForIos() }
    static func runRecordingStorageContract() -> String? { IosSharedTestEntryKt.runRecordingStorageContractForIos() }
    static func runCaptureRingSuite() -> String? { IosSharedTestEntryKt.runCaptureRingSuiteForIos() }
}
