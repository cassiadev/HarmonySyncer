import XCTest
@testable import HarmonySyncerTestHost

final class HarmonySyncerTests: XCTestCase {
    @MainActor func testAudioPreviewScreenSuite() { assertSharedSuite(SharedTestBridge.runAudioPreviewScreenSuite()) }
    func testAudioPreviewSessionSuite() { assertSharedSuite(SharedTestBridge.runAudioPreviewSessionSuite()) }
    func testAlignedTracksSuite() { assertSharedSuite(SharedTestBridge.runAlignedTracksSuite()) }
    func testClickScheduleSuite() { assertSharedSuite(SharedTestBridge.runClickScheduleSuite()) }
    func testClickTrackSuite() { assertSharedSuite(SharedTestBridge.runClickTrackSuite()) }
    func testCountInTakeSuite() { assertSharedSuite(SharedTestBridge.runCountInTakeSuite()) }
    func testPcmAlignmentAndMixingSuite() { assertSharedSuite(SharedTestBridge.runPcmAlignmentAndMixingSuite()) }
    func testPcmAlignmentSuite() { assertSharedSuite(SharedTestBridge.runPcmAlignmentSuite()) }
    func testPcmMixerSuite() { assertSharedSuite(SharedTestBridge.runPcmMixerSuite()) }
    func testPcmPreviewSuite() { assertSharedSuite(SharedTestBridge.runPcmPreviewSuite()) }
    func testPreviewClickAlignmentSuite() { assertSharedSuite(SharedTestBridge.runPreviewClickAlignmentSuite()) }
    func testPreviewLongFileSuite() { assertSharedSuite(SharedTestBridge.runPreviewLongFileSuite()) }
    func testPreviewQualitySuite() { assertSharedSuite(SharedTestBridge.runPreviewQualitySuite()) }
    func testTakeLoopSuite() { assertSharedSuite(SharedTestBridge.runTakeLoopSuite()) }
    func testThemeContrastSuite() { assertSharedSuite(SharedTestBridge.runThemeContrastSuite()) }
    func testWavPcmParserSuite() { assertSharedSuite(SharedTestBridge.runWavPcmParserSuite()) }
    func testWavPcmWriterSuite() { assertSharedSuite(SharedTestBridge.runWavPcmWriterSuite()) }
    func testM4aImportContract() { assertSharedSuite(SharedTestBridge.runM4aImportContract()) }
    func testMetronomeSettingsContract() { assertSharedSuite(SharedTestBridge.runMetronomeSettingsContract()) }
    func testBundledSampleContract() { assertSharedSuite(SharedTestBridge.runBundledSampleContract()) }
    func testRecordingStorageContract() { assertSharedSuite(SharedTestBridge.runRecordingStorageContract()) }
    func testCaptureRingSuite() { assertSharedSuite(SharedTestBridge.runCaptureRingSuite()) }

    private func assertSharedSuite(_ failure: String?, file: StaticString = #filePath, line: UInt = #line) {
        if let failure {
            XCTFail(failure, file: file, line: line)
        }
    }
}
