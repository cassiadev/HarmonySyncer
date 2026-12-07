package com.cassiadev.harmonysyncer.tests

import com.cassiadev.harmonysyncer.audio.AudioPreviewSession
import com.cassiadev.harmonysyncer.audio.CaptureStamp
import com.cassiadev.harmonysyncer.audio.FrameTime
import com.cassiadev.harmonysyncer.audio.LoadedAudioFile
import com.cassiadev.harmonysyncer.audio.MICROPHONE_DENIED_MESSAGE
import com.cassiadev.harmonysyncer.audio.MICROPHONE_UNAVAILABLE_MESSAGE
import com.cassiadev.harmonysyncer.audio.MIX_EXPORTED_NOTICE
import com.cassiadev.harmonysyncer.audio.MIX_EXPORT_FAILED_MESSAGE
import com.cassiadev.harmonysyncer.audio.MIX_SAMPLE_CREDIT_NOTICE
import com.cassiadev.harmonysyncer.audio.MetronomeSettings
import com.cassiadev.harmonysyncer.audio.MixSettings
import com.cassiadev.harmonysyncer.audio.PcmClip
import com.cassiadev.harmonysyncer.audio.PreviewPhase
import com.cassiadev.harmonysyncer.audio.RECORDING_INTERRUPTED_NOTICE
import com.cassiadev.harmonysyncer.audio.RECORDING_SAVE_LOST_MESSAGE
import com.cassiadev.harmonysyncer.audio.RECORDING_SAVE_RETRY_MESSAGE
import com.cassiadev.harmonysyncer.audio.RECORDING_TIME_LIMIT_NOTICE
import com.cassiadev.harmonysyncer.audio.RecordedTake
import com.cassiadev.harmonysyncer.audio.TakeAnchor
import com.cassiadev.harmonysyncer.audio.TakeStopReason
import com.cassiadev.harmonysyncer.audio.TrackSlot
import com.cassiadev.harmonysyncer.audio.buildRecordingBaseName
import com.cassiadev.harmonysyncer.audio.buildRecoveredNotice
import com.cassiadev.harmonysyncer.audio.encodeWavPcm16
import com.cassiadev.harmonysyncer.audio.normalizePreviewRates
import com.cassiadev.harmonysyncer.audio.preparePreview
import com.cassiadev.harmonysyncer.audio.readWavPcm16
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
object AudioPreviewSessionSuite {
    val tests: List<NamedTest> = listOf(
        NamedTest("failedReplacementKeepsCachedAudioAndAdjustmentSettings", ::failedReplacementKeepsCachedAudioAndAdjustmentSettings),
        NamedTest("differentRateM4aReplacementPermitsPlayAndResetsOnlyOffset", ::differentRateM4aReplacementPermitsPlayAndResetsOnlyOffset),
        NamedTest("loadingAndPlaybackReserveControlsImmediatelyAndIgnoreRepeatedActions", ::loadingAndPlaybackReserveControlsImmediatelyAndIgnoreRepeatedActions),
        NamedTest("stopDuringRenderingNeverSendsCanceledAudioToPlayback", ::stopDuringRenderingNeverSendsCanceledAudioToPlayback),
        NamedTest("oldPlaybackFinallyCannotClearTheNextPlaybackSession", ::oldPlaybackFinallyCannotClearTheNextPlaybackSession),
        NamedTest("closeCancelsPlaybackAndClosesItsOwnedScopeExactlyOnce", ::closeCancelsPlaybackAndClosesItsOwnedScopeExactlyOnce),
        NamedTest("closeCancelsLoadingAndPreventsALateSelectionFromChangingState", ::closeCancelsLoadingAndPreventsALateSelectionFromChangingState),
        NamedTest("playbackFailureRestoresEditingAndPermitsAnotherAttempt", ::playbackFailureRestoresEditingAndPermitsAnotherAttempt),
        NamedTest("repeatPreviewsReuseNormalizedClipsUntilAFileChanges", ::repeatPreviewsReuseNormalizedClipsUntilAFileChanges),
        NamedTest("closeDropsTheNormalizedClips", ::closeDropsTheNormalizedClips),
        NamedTest("normalizationStoppedBeforeItFinishesIsNotReused", ::normalizationStoppedBeforeItFinishesIsNotReused),
        NamedTest("phaseTellsLoadingRenderingAndPlaybackApart", ::phaseTellsLoadingRenderingAndPlaybackApart),
        NamedTest("stoppingWhileAFileLoadsKeepsTheLoadInProgress", ::stoppingWhileAFileLoadsKeepsTheLoadInProgress),
        NamedTest("failedLoadRecordsItsSlotUntilAnotherActionReplacesTheError", ::failedLoadRecordsItsSlotUntilAnotherActionReplacesTheError),
        NamedTest("settingsAndPlaybackErrorsAreNotTiedToASlot", ::settingsAndPlaybackErrorsAreNotTiedToASlot),
        NamedTest("sampleFillsBothSlotsResetsOnlyOffsetAndMarksTheTracks", ::sampleFillsBothSlotsResetsOnlyOffsetAndMarksTheTracks),
        NamedTest("failedSampleLoadKeepsExistingClipsAndIsNotTiedToASlot", ::failedSampleLoadKeepsExistingClipsAndIsNotTiedToASlot),
        NamedTest("sampleLoadIgnoresRepeatedAndConcurrentRequests", ::sampleLoadIgnoresRepeatedAndConcurrentRequests),
        NamedTest("closeDuringSampleLoadPreventsALateResult", ::closeDuringSampleLoadPreventsALateResult),
        NamedTest("buildsTheRecordingNameFromSlotAndTimestamp", ::buildsTheRecordingNameFromSlotAndTimestamp),
        NamedTest("recordingFillsTheSlotAndResetsTheOffset", ::recordingFillsTheSlotAndResetsTheOffset),
        NamedTest("progressUpdatesTheElapsedTime", ::progressUpdatesTheElapsedTime),
        NamedTest("timeLimitAndInterruptionLeaveANotice", ::timeLimitAndInterruptionLeaveANotice),
        NamedTest("nextEditClearsTheNotice", ::nextEditClearsTheNotice),
        NamedTest("saveFailureKeepsTheTakeAndWinsOverTheNotice", ::saveFailureKeepsTheTakeAndWinsOverTheNotice),
        NamedTest("successfulSaveDeletesTheDraft", ::successfulSaveDeletesTheDraft),
        NamedTest("emptyTakeKeepsTheSlotAndSkipsSaving", ::emptyTakeKeepsTheSlotAndSkipsSaving),
        NamedTest("stopDuringCountInDiscardsTheTake", ::stopDuringCountInDiscardsTheTake),
        NamedTest("interruptionDuringCountInAlsoDiscards", ::interruptionDuringCountInAlsoDiscards),
        NamedTest("takeAsLongAsTheCountInIsSaved", ::takeAsLongAsTheCountInIsSaved),
        NamedTest("recorderFailureReportsTheMessage", ::recorderFailureReportsTheMessage),
        NamedTest("recorderFailureKeepsTheSlotItWouldHaveReplaced", ::recorderFailureKeepsTheSlotItWouldHaveReplaced),
        NamedTest("deniedMicrophoneReportsTheMessage", ::deniedMicrophoneReportsTheMessage),
        NamedTest("editingIsIgnoredWhileRecording", ::editingIsIgnoredWhileRecording),
        NamedTest("stopRequestsDuringSavingChangeNothing", ::stopRequestsDuringSavingChangeNothing),
        NamedTest("closeWhileRecordingStillSavesWithoutFillingTheSlot", ::closeWhileRecordingStillSavesWithoutFillingTheSlot),
        NamedTest("recoveryNoticeReportsTheCountAndIgnoresOverlappingRequests", ::recoveryNoticeReportsTheCountAndIgnoresOverlappingRequests),
        NamedTest("recoveryThatEndsDuringATakeShowsItsNoticeAfterTheTake", ::recoveryThatEndsDuringATakeShowsItsNoticeAfterTheTake),
        NamedTest("metronomeSettingsLoadAtStartAndSaveOnChange", ::metronomeSettingsLoadAtStartAndSaveOnChange),
        NamedTest("metronomeTakeUsesTheSettingsSavedWithoutAPreviewAndFreezesThem", ::metronomeTakeUsesTheSettingsSavedWithoutAPreviewAndFreezesThem),
        NamedTest("takeWithoutMetronomePassesNoAnchor", ::takeWithoutMetronomePassesNoAnchor),
        NamedTest("stopWhilePreparingSavesNothing", ::stopWhilePreparingSavesNothing),
        NamedTest("standaloneMetronomeWithClicksRestartsOnChangeAndStopsWithStop", ::standaloneMetronomeWithClicksRestartsOnChangeAndStopsWithStop),
        NamedTest("standaloneMetronomeWithoutClicksUsesTheLead", ::standaloneMetronomeWithoutClicksUsesTheLead),
        NamedTest("turningClicksOnWhileRunningStartsAClickTrack", ::turningClicksOnWhileRunningStartsAClickTrack),
        NamedTest("turningClicksOffWhileRunningStopsTheClickTrack", ::turningClicksOffWhileRunningStopsTheClickTrack),
        NamedTest("standaloneMetronomeKeepsShowingBeatsAfterItsClickTrackFails", ::standaloneMetronomeKeepsShowingBeatsAfterItsClickTrackFails),
        NamedTest("closeStopsARunningMetronome", ::closeStopsARunningMetronome),
        NamedTest("metronomeBlocksOtherControls", ::metronomeBlocksOtherControls),
        NamedTest("exportedMixHoldsThePreviewedSamplesAtTheHigherRate", ::exportedMixHoldsThePreviewedSamplesAtTheHigherRate),
        NamedTest("mixLongerThanSixtySecondsIsSavedWhole", ::mixLongerThanSixtySecondsIsSavedWhole),
        NamedTest("onlyMixesWithASampleCarryTheCreditNotice", ::onlyMixesWithASampleCarryTheCreditNotice),
        NamedTest("mutedSampleAddsNoCreditNotice", ::mutedSampleAddsNoCreditNotice),
        NamedTest("failedSaveExplainsItUnlocksAndPermitsAnotherAttempt", ::failedSaveExplainsItUnlocksAndPermitsAnotherAttempt),
        NamedTest("exportReservesControlsImmediatelyAndIgnoresRepeatedActions", ::exportReservesControlsImmediatelyAndIgnoresRepeatedActions),
        NamedTest("stopDuringExportKeepsSaving", ::stopDuringExportKeepsSaving),
        NamedTest("closeWhileMixingCancelsTheExportBeforeItSaves", ::closeWhileMixingCancelsTheExportBeforeItSaves),
        NamedTest("closeAfterTheWriteStartsFinishesTheSaveAndLeavesTheClosedStateAlone", ::closeAfterTheWriteStartsFinishesTheSaveAndLeavesTheClosedStateAlone),
        NamedTest("exportKeepsItsNormalizedClipsForTheNextPreview", ::exportKeepsItsNormalizedClipsForTheNextPreview),
        NamedTest("recoveryNoticeDuringExportStaysWithTheSavedNotice", ::recoveryNoticeDuringExportStaysWithTheSavedNotice),
        NamedTest("recoveryThatEndsAfterTheExportKeepsTheSavedNotice", ::recoveryThatEndsAfterTheExportKeepsTheSavedNotice),
    )

    private data class RenderRequest(val a: PcmClip, val b: PcmClip, val settings: MixSettings)

    private class FakeAudioHarness(
        private val testScope: TestScope,
        metronome: MetronomeSettings = MetronomeSettings(useForRecording = false),
    ) {
        private val dispatcher = StandardTestDispatcher(testScope.testScheduler)
        val ownedJob = SupervisorJob()
        val renderRequests = mutableListOf<RenderRequest>()
        val playedClips = mutableListOf<PcmClip>()
        var renderBlock: suspend (PcmClip, PcmClip, MixSettings) -> PcmClip = { a, _, _ -> a }
        var playBlock: suspend (PcmClip) -> Unit = {}
        var stopCalls = 0
        var closeCalls = 0
        var sampleBlock: suspend () -> Pair<LoadedAudioFile, LoadedAudioFile> = { error("Set sampleBlock in the test") }
        var normalizeBlock: suspend (PcmClip, PcmClip) -> Pair<PcmClip, PcmClip> = { a, b -> a to b }
        var normalizeCalls = 0
        var encodeBlock: (PcmClip) -> ByteArray = ::encodeWavPcm16
        var recordBlock: suspend (String, () -> Boolean, (Long) -> Unit) -> RecordedTake = { _, shouldStop, _ ->
            waitForStop(shouldStop)
        }
        val savedRecordings = mutableListOf<Pair<String, ByteArray>>()
        var saveBlock: suspend (String, ByteArray) -> Unit = { name, wav -> savedRecordings += name to wav }
        var recoverBlock: suspend () -> Int = { 0 }
        var recoverCalls = 0
        val receivedAnchors = mutableListOf<TakeAnchor?>()
        var anchoredRecordBlock: suspend (String, () -> Boolean, (Long) -> Unit, TakeAnchor?) -> RecordedTake =
            { baseName, shouldStop, onProgress, _ -> recordBlock(baseName, shouldStop, onProgress) }
        val savedMetronome = mutableListOf<MetronomeSettings>()
        var now = 0L
        val clickStops = mutableListOf<() -> Boolean>()
        val clickStarts = mutableListOf<(Long) -> Unit>()
        val clickRecording = mutableListOf<Boolean>()
        val restartCalls = mutableListOf<MetronomeSettings>()
        var clickFailure: Exception? = null
        val controller = AudioPreviewSession<String>(
            scope = CoroutineScope(ownedJob + dispatcher),
            ioDispatcher = dispatcher,
            renderDispatcher = dispatcher,
            loadFile = { error("Use the supplied test loader") },
            render = { a, b, settings ->
                renderRequests += RenderRequest(a, b, settings)
                renderBlock(a, b, settings)
            },
            playPreview = { clip ->
                playedClips += clip
                playBlock(clip)
            },
            stopPlayback = { stopCalls++ },
            closePlayback = { closeCalls++ },
            loadSamplePair = { sampleBlock() },
            normalize = { a, b ->
                normalizeCalls++
                normalizeBlock(a, b)
            },
            encodeWav = { encodeBlock(it) },
            recordTake = { baseName, shouldStop, onProgress, anchor ->
                receivedAnchors += anchor
                anchoredRecordBlock(baseName, shouldStop, onProgress, anchor)
            },
            saveRecording = { name, wav -> saveBlock(name, wav) },
            recoverRecordings = {
                recoverCalls++
                recoverBlock()
            },
            fileTimestamp = { "20261026-153012" },
            loadMetronome = { metronome },
            saveMetronome = { savedMetronome += it },
            playClicks = { _, recording, _, shouldStop, onCountInStart ->
                clickFailure?.let { throw it }
                clickRecording += recording
                clickStops += shouldStop
                clickStarts += onCountInStart
                while (!shouldStop()) delay(10)
            },
            restartClicks = { restartCalls += it },
            nanoTime = { now },
        )

        suspend fun waitForStop(shouldStop: () -> Boolean): RecordedTake {
            while (!shouldStop()) delay(10)
            return RecordedTake(PcmClip(shortArrayOf(1, 2, 3), 48_000), TakeStopReason.Requested, null)
        }

        fun holdSaves(): CompletableDeferred<Unit> {
            val gate = CompletableDeferred<Unit>()
            saveBlock = { name, wav ->
                gate.await()
                savedRecordings += name to wav
            }
            return gate
        }

        fun useRealMixing() {
            normalizeBlock = { a, b -> normalizePreviewRates(a, b) }
            renderBlock = { a, b, settings -> preparePreview(a, b, settings) }
        }

        fun selectPair(a: LoadedAudioFile, b: LoadedAudioFile) {
            controller.selectFile(TrackSlot.A) { a }
            testScope.runCurrent()
            controller.selectFile(TrackSlot.B) { b }
            testScope.runCurrent()
        }
    }

    private fun buildAudio(name: String, sampleRate: Int = 48_000) =
        LoadedAudioFile(name, PcmClip(shortArrayOf(1_000, 2_000, 3_000), sampleRate))

    private fun buildDraft(name: String, intact: Boolean): InMemoryTakeDraft {
        val draft = InMemoryTakeDraft("$name.wav")
        if (intact) draft.append(shortArrayOf(1, 2), 0, 2)
        draft.close()
        if (!intact) draft.append(shortArrayOf(1), 0, 1)
        return draft
    }

    private fun TestScope.recordCountInTake(samples: Int, reason: TakeStopReason, draftName: String): Pair<FakeAudioHarness, InMemoryTakeDraft> {
        val harness = FakeAudioHarness(this, metronome = MetronomeSettings(useForRecording = true, clickOn = false))
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        val draft = buildDraft(draftName, intact = true)
        harness.anchoredRecordBlock = { _, _, _, _ -> RecordedTake(PcmClip(ShortArray(samples), 48_000), reason, draft) }
        harness.controller.startRecording(TrackSlot.A)
        advanceUntilIdle()
        return harness to draft
    }

    fun failedReplacementKeepsCachedAudioAndAdjustmentSettings() = runTest {
        val harness = FakeAudioHarness(this)
        val a = buildAudio("original-a.wav")
        val b = buildAudio("original-b.wav")
        harness.selectPair(a, b)
        val settings = MixSettings(volumeA = 0.3f, volumeB = 0.7f, offsetMs = 100)
        harness.controller.updateSettings(settings)

        harness.controller.selectFile(TrackSlot.A) {
            throw IllegalArgumentException("지원하지 않는 파일입니다.")
        }
        runCurrent()

        assertEquals(a.name, harness.controller.state.trackA?.name)
        assertEquals(b.name, harness.controller.state.trackB?.name)
        assertEquals(settings, harness.controller.state.settings)
        assertEquals("지원하지 않는 파일입니다.", harness.controller.state.error)
        assertTrue(harness.controller.state.canPlay)
        harness.controller.play()
        runCurrent()
        assertSame(a.clip, harness.renderRequests.single().a)
        assertSame(b.clip, harness.renderRequests.single().b)
        assertEquals(settings, harness.renderRequests.single().settings)
        harness.controller.close()
    }

    fun differentRateM4aReplacementPermitsPlayAndResetsOnlyOffset() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        harness.controller.updateSettings(MixSettings(0.2f, 0.4f, -100))

        harness.controller.selectFile(TrackSlot.B) { buildAudio("phone-recording.m4a", 44_100) }
        runCurrent()

        assertEquals("phone-recording.m4a", harness.controller.state.trackB?.name)
        assertEquals(MixSettings(0.2f, 0.4f, 0), harness.controller.state.settings)
        assertTrue(harness.controller.state.canPlay)
        assertEquals(null, harness.controller.state.error)
        harness.controller.play()
        runCurrent()
        assertEquals(1, harness.renderRequests.size)
        assertEquals(44_100, harness.renderRequests.single().b.sampleRate)
        harness.controller.close()
    }

    fun loadingAndPlaybackReserveControlsImmediatelyAndIgnoreRepeatedActions() = runTest {
        val harness = FakeAudioHarness(this)
        val loading = CompletableDeferred<LoadedAudioFile>()
        harness.controller.selectFile(TrackSlot.A) { loading.await() }
        assertTrue(harness.controller.state.isLoading)
        assertFalse(harness.controller.state.canEdit)
        harness.controller.selectFile(TrackSlot.B) { error("Must not load while busy") }
        harness.controller.updateSettings(MixSettings(volumeA = 0f))
        harness.controller.play()
        assertEquals(MixSettings(), harness.controller.state.settings)
        runCurrent()
        loading.complete(buildAudio("a.wav"))
        runCurrent()
        assertEquals(null, harness.controller.state.trackB)
        harness.controller.selectFile(TrackSlot.B) { buildAudio("b.wav") }
        runCurrent()

        val rendering = CompletableDeferred<PcmClip>()
        val playing = CompletableDeferred<Unit>()
        harness.renderBlock = { _, _, _ -> rendering.await() }
        harness.playBlock = { playing.await() }
        harness.controller.play()
        assertTrue(harness.controller.state.isPlaying)
        assertFalse(harness.controller.state.canEdit)
        harness.controller.play()
        harness.controller.updateSettings(MixSettings(volumeB = 0f))
        harness.controller.selectFile(TrackSlot.A) { error("Must not replace during playback") }
        runCurrent()
        assertEquals(1, harness.renderRequests.size)
        assertEquals(MixSettings(), harness.controller.state.settings)
        rendering.complete(buildAudio("preview.wav").clip)
        runCurrent()
        assertTrue(harness.controller.state.isPlaying)
        playing.complete(Unit)
        runCurrent()
        assertFalse(harness.controller.state.isPlaying)
        assertTrue(harness.controller.state.canEdit)
        harness.controller.close()
    }

    fun stopDuringRenderingNeverSendsCanceledAudioToPlayback() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        val rendering = CompletableDeferred<PcmClip>()
        harness.renderBlock = { _, _, _ -> rendering.await() }
        harness.controller.play()
        runCurrent()
        assertEquals(1, harness.renderRequests.size)

        harness.controller.stop()
        assertFalse(harness.controller.state.isPlaying)
        rendering.complete(buildAudio("obsolete.wav").clip)
        runCurrent()
        assertTrue(harness.playedClips.isEmpty())

        harness.renderBlock = { a, _, _ -> a }
        harness.controller.play()
        runCurrent()
        assertEquals(1, harness.playedClips.size)
        assertFalse(harness.controller.state.isPlaying)
        harness.controller.close()
    }

    fun oldPlaybackFinallyCannotClearTheNextPlaybackSession() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        val finishOldCleanup = CompletableDeferred<Unit>()
        val finishNewPlayback = CompletableDeferred<Unit>()
        var oldCleanupStarted = false
        var playCount = 0
        harness.playBlock = {
            if (++playCount == 1) {
                try {
                    awaitCancellation()
                } finally {
                    oldCleanupStarted = true
                    withContext(NonCancellable) { finishOldCleanup.await() }
                }
            } else {
                finishNewPlayback.await()
            }
        }
        harness.controller.play()
        runCurrent()
        harness.controller.stop()
        runCurrent()
        assertTrue(oldCleanupStarted)

        harness.controller.play()
        runCurrent()
        assertEquals(2, playCount)
        assertTrue(harness.controller.state.isPlaying)
        finishOldCleanup.complete(Unit)
        runCurrent()
        assertTrue(harness.controller.state.isPlaying)
        finishNewPlayback.complete(Unit)
        runCurrent()
        assertFalse(harness.controller.state.isPlaying)
        harness.controller.close()
    }

    fun closeCancelsPlaybackAndClosesItsOwnedScopeExactlyOnce() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        var playbackCleanedUp = false
        harness.playBlock = {
            try {
                awaitCancellation()
            } finally {
                playbackCleanedUp = true
            }
        }
        harness.controller.play()
        runCurrent()
        harness.controller.close()
        harness.controller.close()
        runCurrent()

        assertTrue(playbackCleanedUp)
        assertFalse(harness.controller.state.isPlaying)
        assertFalse(harness.ownedJob.isActive)
        assertEquals(1, harness.stopCalls)
        assertEquals(1, harness.closeCalls)
        harness.controller.play()
        runCurrent()
        assertEquals(1, harness.playedClips.size)
    }

    fun closeCancelsLoadingAndPreventsALateSelectionFromChangingState() = runTest {
        val harness = FakeAudioHarness(this)
        val loading = CompletableDeferred<LoadedAudioFile>()
        harness.controller.selectFile(TrackSlot.A) { loading.await() }
        runCurrent()
        harness.controller.close()
        loading.complete(buildAudio("late.wav"))
        runCurrent()
        assertFalse(harness.controller.state.isLoading)
        assertEquals(null, harness.controller.state.trackA)
        assertFalse(harness.ownedJob.isActive)

        harness.controller.selectFile(TrackSlot.B) { error("Must not load after close") }
        harness.controller.updateSettings(MixSettings(offsetMs = 50))
        runCurrent()
        assertEquals(null, harness.controller.state.trackB)
        assertEquals(MixSettings(), harness.controller.state.settings)
    }

    fun playbackFailureRestoresEditingAndPermitsAnotherAttempt() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        harness.playBlock = { throw IllegalStateException("재생 장치를 준비할 수 없습니다.") }
        harness.controller.play()
        runCurrent()
        assertFalse(harness.controller.state.isPlaying)
        assertTrue(harness.controller.state.canEdit)
        assertNotNull(harness.controller.state.error)

        harness.playBlock = {}
        harness.controller.play()
        runCurrent()
        assertEquals(2, harness.playedClips.size)
        assertEquals(null, harness.controller.state.error)
        harness.controller.close()
    }

    fun repeatPreviewsReuseNormalizedClipsUntilAFileChanges() = runTest {
        val harness = FakeAudioHarness(this)
        harness.normalizeBlock = { a, b -> PcmClip(a.samples, 96_000) to PcmClip(b.samples, 96_000) }
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))

        harness.controller.play()
        runCurrent()
        harness.controller.updateSettings(MixSettings(offsetMs = 120))
        harness.controller.play()
        runCurrent()
        assertEquals(1, harness.normalizeCalls)
        assertEquals(96_000, harness.renderRequests.last().a.sampleRate)
        assertEquals(120, harness.renderRequests.last().settings.offsetMs)

        harness.controller.selectFile(TrackSlot.B) { buildAudio("c.wav") }
        runCurrent()
        harness.controller.play()
        runCurrent()
        assertEquals(2, harness.normalizeCalls)
        harness.controller.close()
    }

    fun closeDropsTheNormalizedClips() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        harness.controller.play()
        runCurrent()
        assertTrue(harness.controller.hasNormalizedClips)

        harness.controller.close()
        assertFalse(harness.controller.hasNormalizedClips)
    }

    fun normalizationStoppedBeforeItFinishesIsNotReused() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        harness.normalizeBlock = { _, _ -> awaitCancellation() }
        harness.controller.play()
        runCurrent()
        harness.controller.stop()
        runCurrent()

        harness.normalizeBlock = { a, b -> a to b }
        harness.controller.play()
        runCurrent()
        assertEquals(2, harness.normalizeCalls)
        assertEquals(1, harness.playedClips.size)
        harness.controller.close()
    }

    fun phaseTellsLoadingRenderingAndPlaybackApart() = runTest {
        val harness = FakeAudioHarness(this)
        val loading = CompletableDeferred<LoadedAudioFile>()
        harness.controller.selectFile(TrackSlot.B) { loading.await() }
        assertEquals(PreviewPhase.Loading(TrackSlot.B), harness.controller.state.phase)
        loading.complete(buildAudio("b.wav"))
        runCurrent()
        assertEquals(PreviewPhase.Idle, harness.controller.state.phase)
        harness.controller.selectFile(TrackSlot.A) { buildAudio("a.wav") }
        runCurrent()

        val rendering = CompletableDeferred<PcmClip>()
        val playing = CompletableDeferred<Unit>()
        harness.renderBlock = { _, _, _ -> rendering.await() }
        harness.playBlock = { playing.await() }
        harness.controller.play()
        assertEquals(PreviewPhase.Rendering, harness.controller.state.phase)
        rendering.complete(buildAudio("preview.wav").clip)
        runCurrent()
        assertEquals(PreviewPhase.Playing, harness.controller.state.phase)
        playing.complete(Unit)
        runCurrent()
        assertEquals(PreviewPhase.Idle, harness.controller.state.phase)
        harness.controller.close()
    }

    fun stoppingWhileAFileLoadsKeepsTheLoadInProgress() = runTest {
        val harness = FakeAudioHarness(this)
        val loading = CompletableDeferred<LoadedAudioFile>()
        harness.controller.selectFile(TrackSlot.A) { loading.await() }
        runCurrent()

        harness.controller.stop()
        assertEquals(PreviewPhase.Loading(TrackSlot.A), harness.controller.state.phase)
        assertFalse(harness.controller.state.canEdit)

        loading.complete(buildAudio("a.wav"))
        runCurrent()
        assertEquals("a.wav", harness.controller.state.trackA?.name)
        assertEquals(PreviewPhase.Idle, harness.controller.state.phase)
        harness.controller.close()
    }

    fun failedLoadRecordsItsSlotUntilAnotherActionReplacesTheError() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))

        harness.controller.selectFile(TrackSlot.B) { throw IllegalArgumentException("읽을 수 없음") }
        runCurrent()
        assertEquals(TrackSlot.B, harness.controller.state.failedSlot)

        harness.controller.selectFile(TrackSlot.A) { buildAudio("new-a.wav") }
        assertEquals(null, harness.controller.state.failedSlot)
        runCurrent()

        harness.controller.selectFile(TrackSlot.A) { throw IllegalArgumentException("읽을 수 없음") }
        runCurrent()
        assertEquals(TrackSlot.A, harness.controller.state.failedSlot)
        harness.controller.play()
        assertEquals(null, harness.controller.state.failedSlot)
        harness.controller.close()
    }

    fun settingsAndPlaybackErrorsAreNotTiedToASlot() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        harness.controller.selectFile(TrackSlot.B) { throw IllegalArgumentException("읽을 수 없음") }
        runCurrent()
        harness.controller.updateSettings(MixSettings(offsetMs = 999))
        assertNotNull(harness.controller.state.error)
        assertEquals(null, harness.controller.state.failedSlot)

        harness.renderBlock = { _, _, _ -> throw IllegalStateException("재생 실패") }
        harness.controller.play()
        runCurrent()
        assertEquals("재생 실패", harness.controller.state.error)
        assertEquals(null, harness.controller.state.failedSlot)
        harness.controller.close()
    }

    fun sampleFillsBothSlotsResetsOnlyOffsetAndMarksTheTracks() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        harness.controller.updateSettings(MixSettings(0.3f, 0.6f, 120))
        val loading = CompletableDeferred<Pair<LoadedAudioFile, LoadedAudioFile>>()
        harness.sampleBlock = { loading.await() }

        harness.controller.loadSample()
        assertEquals(PreviewPhase.LoadingSample, harness.controller.state.phase)
        assertTrue(harness.controller.state.isLoading)
        loading.complete(buildAudio("soprano") to buildAudio("alto"))
        runCurrent()

        with(harness.controller.state) {
            assertEquals("soprano", trackA?.name)
            assertTrue(trackA!!.isSample)
            assertEquals("alto", trackB?.name)
            assertTrue(trackB!!.isSample)
            assertEquals(MixSettings(0.3f, 0.6f, 0), settings)
            assertEquals(PreviewPhase.Idle, phase)
        }
        harness.controller.selectFile(TrackSlot.B) { buildAudio("mine.wav") }
        runCurrent()
        assertFalse(harness.controller.state.trackB!!.isSample)
        assertTrue(harness.controller.state.trackA!!.isSample)
        harness.controller.close()
    }

    fun failedSampleLoadKeepsExistingClipsAndIsNotTiedToASlot() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        harness.controller.selectFile(TrackSlot.B) { throw IllegalArgumentException("읽을 수 없음") }
        runCurrent()
        harness.sampleBlock = { throw IllegalStateException("샘플을 읽을 수 없음") }

        harness.controller.loadSample()
        runCurrent()

        assertEquals("a.wav", harness.controller.state.trackA?.name)
        assertEquals("b.wav", harness.controller.state.trackB?.name)
        assertEquals("샘플을 읽을 수 없음", harness.controller.state.error)
        assertEquals(null, harness.controller.state.failedSlot)
        assertEquals(PreviewPhase.Idle, harness.controller.state.phase)
        harness.controller.close()
    }

    fun sampleLoadIgnoresRepeatedAndConcurrentRequests() = runTest {
        val harness = FakeAudioHarness(this)
        var loads = 0
        val loading = CompletableDeferred<Pair<LoadedAudioFile, LoadedAudioFile>>()
        harness.sampleBlock = { loads++; loading.await() }
        harness.controller.loadSample()
        harness.controller.loadSample()
        harness.controller.selectFile(TrackSlot.A) { error("Must not load while the sample loads") }
        runCurrent()
        assertEquals(1, loads)
        loading.complete(buildAudio("s") to buildAudio("a"))
        runCurrent()

        val fileLoading = CompletableDeferred<LoadedAudioFile>()
        harness.controller.selectFile(TrackSlot.A) { fileLoading.await() }
        harness.controller.loadSample()
        runCurrent()
        assertEquals(1, loads)
        harness.controller.close()
    }

    fun closeDuringSampleLoadPreventsALateResult() = runTest {
        val harness = FakeAudioHarness(this)
        val loading = CompletableDeferred<Pair<LoadedAudioFile, LoadedAudioFile>>()
        harness.sampleBlock = { withContext(NonCancellable) { loading.await() } }
        harness.controller.loadSample()
        runCurrent()
        harness.controller.close()
        loading.complete(buildAudio("s") to buildAudio("a"))
        runCurrent()
        assertEquals(null, harness.controller.state.trackA)
        assertEquals(null, harness.controller.state.trackB)
    }

    fun buildsTheRecordingNameFromSlotAndTimestamp() {
        assertEquals("HarmonySyncer-A-20261026-153012", buildRecordingBaseName(TrackSlot.A, "20261026-153012"))
    }

    fun recordingFillsTheSlotAndResetsTheOffset() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        harness.controller.updateSettings(MixSettings(offsetMs = 100))

        harness.controller.startRecording(TrackSlot.A)
        runCurrent()
        assertEquals(PreviewPhase.Recording(TrackSlot.A, 0), harness.controller.state.phase)
        harness.controller.stopRecording()
        advanceUntilIdle()

        val state = harness.controller.state
        assertEquals("HarmonySyncer-A-20261026-153012.wav", state.trackA?.name)
        assertEquals("b.wav", state.trackB?.name)
        assertEquals(0, state.settings.offsetMs)
        assertEquals(null, state.notice)
        assertEquals(null, state.error)
        assertEquals(PreviewPhase.Idle, state.phase)
        assertFalse(harness.controller.hasNormalizedClips)
        val (savedName, wav) = harness.savedRecordings.single()
        assertEquals("HarmonySyncer-A-20261026-153012.wav", savedName)
        assertContentEquals(shortArrayOf(1, 2, 3), readWavPcm16(wav).samples)
    }

    fun progressUpdatesTheElapsedTime() = runTest {
        val harness = FakeAudioHarness(this)
        harness.recordBlock = { _, shouldStop, onProgress ->
            onProgress(1_200)
            harness.waitForStop(shouldStop)
        }

        harness.controller.startRecording(TrackSlot.B)
        runCurrent()

        assertEquals(PreviewPhase.Recording(TrackSlot.B, 1_200), harness.controller.state.phase)
        harness.controller.stopRecording()
        advanceUntilIdle()
    }

    fun timeLimitAndInterruptionLeaveANotice() = runTest {
        for ((reason, expected) in listOf(
            TakeStopReason.TimeLimit to RECORDING_TIME_LIMIT_NOTICE,
            TakeStopReason.Interrupted to RECORDING_INTERRUPTED_NOTICE,
        )) {
            val harness = FakeAudioHarness(this)
            harness.recordBlock = { _, _, _ -> RecordedTake(PcmClip(shortArrayOf(1), 48_000), reason, null) }
            harness.controller.startRecording(TrackSlot.A)
            advanceUntilIdle()
            assertEquals(expected, harness.controller.state.notice)
        }

        val harness = FakeAudioHarness(this)
        harness.controller.startRecording(TrackSlot.A)
        runCurrent()
        harness.controller.interruptRecording()
        advanceUntilIdle()
        assertEquals(RECORDING_INTERRUPTED_NOTICE, harness.controller.state.notice)
    }

    fun nextEditClearsTheNotice() = runTest {
        val harness = FakeAudioHarness(this)
        harness.controller.startRecording(TrackSlot.A)
        runCurrent()
        harness.controller.interruptRecording()
        advanceUntilIdle()

        harness.controller.updateSettings(MixSettings(volumeA = 0.5f))

        assertEquals(null, harness.controller.state.notice)
    }

    fun saveFailureKeepsTheTakeAndWinsOverTheNotice() = runTest {
        for ((intact, expected) in listOf(true to RECORDING_SAVE_RETRY_MESSAGE, false to RECORDING_SAVE_LOST_MESSAGE)) {
            val harness = FakeAudioHarness(this)
            val draft = buildDraft("take-$intact", intact)
            harness.recordBlock = { _, _, _ -> RecordedTake(PcmClip(shortArrayOf(1, 2), 48_000), TakeStopReason.TimeLimit, draft) }
            harness.saveBlock = { _, _ -> error("storage full") }

            harness.controller.startRecording(TrackSlot.A)
            advanceUntilIdle()

            val state = harness.controller.state
            assertEquals("take-$intact.wav", state.trackA?.name)
            assertEquals(expected, state.error)
            assertEquals(null, state.notice)
            assertFalse(draft.deleted)
            assertTrue(draft.released)
        }
    }

    fun successfulSaveDeletesTheDraft() = runTest {
        val harness = FakeAudioHarness(this)
        val draft = buildDraft("take", intact = true)
        harness.recordBlock = { _, _, _ -> RecordedTake(PcmClip(shortArrayOf(1, 2), 48_000), TakeStopReason.Requested, draft) }

        harness.controller.startRecording(TrackSlot.B)
        advanceUntilIdle()

        assertEquals("take.wav", harness.controller.state.trackB?.name)
        assertTrue(draft.deleted)
        assertTrue(draft.released)
    }

    fun emptyTakeKeepsTheSlotAndSkipsSaving() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        val draft = buildDraft("empty", intact = true)
        harness.recordBlock = { _, _, _ -> RecordedTake(PcmClip(ShortArray(0), 48_000), TakeStopReason.Requested, draft) }

        harness.controller.startRecording(TrackSlot.A)
        advanceUntilIdle()

        assertEquals("a.wav", harness.controller.state.trackA?.name)
        assertTrue(harness.savedRecordings.isEmpty())
        assertEquals(PreviewPhase.Idle, harness.controller.state.phase)
        assertTrue(draft.deleted)
        assertTrue(draft.released)
    }

    fun stopDuringCountInDiscardsTheTake() = runTest {
        val (harness, draft) = recordCountInTake(95_999, TakeStopReason.Requested, "short")

        assertTrue(harness.savedRecordings.isEmpty())
        assertEquals("a.wav", harness.controller.state.trackA?.name)
        assertTrue(draft.deleted)
        assertEquals(null, harness.controller.state.notice)
        assertEquals(PreviewPhase.Idle, harness.controller.state.phase)
        harness.controller.close()
    }

    fun interruptionDuringCountInAlsoDiscards() = runTest {
        val (harness, draft) = recordCountInTake(95_999, TakeStopReason.Interrupted, "cut")

        assertTrue(harness.savedRecordings.isEmpty())
        assertEquals("a.wav", harness.controller.state.trackA?.name)
        assertTrue(draft.deleted)
        assertEquals(null, harness.controller.state.notice)
        harness.controller.close()
    }

    fun takeAsLongAsTheCountInIsSaved() = runTest {
        val (harness, _) = recordCountInTake(96_000, TakeStopReason.Requested, "long")

        assertEquals(1, harness.savedRecordings.size)
        assertEquals("long.wav", harness.controller.state.trackA?.name)
        harness.controller.close()
    }

    fun recorderFailureReportsTheMessage() = runTest {
        val harness = FakeAudioHarness(this)
        harness.recordBlock = { _, _, _ -> throw IllegalStateException(MICROPHONE_UNAVAILABLE_MESSAGE) }

        harness.controller.startRecording(TrackSlot.A)
        advanceUntilIdle()

        assertEquals(MICROPHONE_UNAVAILABLE_MESSAGE, harness.controller.state.error)
        assertEquals(null, harness.controller.state.trackA)
        assertEquals(PreviewPhase.Idle, harness.controller.state.phase)
    }

    fun recorderFailureKeepsTheSlotItWouldHaveReplaced() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        harness.recordBlock = { _, _, _ -> throw IllegalStateException(MICROPHONE_UNAVAILABLE_MESSAGE) }

        harness.controller.startRecording(TrackSlot.A)
        advanceUntilIdle()

        assertEquals("a.wav", harness.controller.state.trackA?.name)
        assertEquals(MICROPHONE_UNAVAILABLE_MESSAGE, harness.controller.state.error)
        assertTrue(harness.savedRecordings.isEmpty())
    }

    fun deniedMicrophoneReportsTheMessage() = runTest {
        val harness = FakeAudioHarness(this)

        harness.controller.reportMicrophoneDenied()

        assertEquals(MICROPHONE_DENIED_MESSAGE, harness.controller.state.error)
    }

    fun editingIsIgnoredWhileRecording() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        harness.controller.startRecording(TrackSlot.A)
        runCurrent()
        val recording = harness.controller.state

        harness.controller.selectFile(TrackSlot.B) { error("Must not load while recording") }
        harness.controller.loadSample()
        harness.controller.play()
        harness.controller.updateSettings(MixSettings(volumeA = 0.1f))
        harness.controller.startRecording(TrackSlot.B)
        runCurrent()

        assertEquals(recording, harness.controller.state)
        assertTrue(harness.renderRequests.isEmpty())
        harness.controller.stopRecording()
        advanceUntilIdle()
    }

    fun stopRequestsDuringSavingChangeNothing() = runTest {
        val harness = FakeAudioHarness(this)
        val saving = CompletableDeferred<Unit>()
        var saves = 0
        harness.saveBlock = { _, _ ->
            saves++
            saving.await()
        }
        harness.controller.startRecording(TrackSlot.A)
        runCurrent()
        harness.controller.stopRecording()
        advanceTimeBy(20)
        runCurrent()
        assertEquals(PreviewPhase.SavingRecording(TrackSlot.A), harness.controller.state.phase)

        harness.controller.stopRecording()
        harness.controller.interruptRecording()
        saving.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, saves)
        assertEquals(null, harness.controller.state.notice)
        assertEquals(PreviewPhase.Idle, harness.controller.state.phase)
    }

    fun closeWhileRecordingStillSavesWithoutFillingTheSlot() = runTest {
        val harness = FakeAudioHarness(this)
        harness.controller.startRecording(TrackSlot.A)
        runCurrent()

        harness.controller.close()
        advanceUntilIdle()

        assertEquals(1, harness.savedRecordings.size)
        assertEquals(null, harness.controller.state.trackA)
    }

    fun recoveryNoticeReportsTheCountAndIgnoresOverlappingRequests() = runTest {
        val harness = FakeAudioHarness(this)
        val recovering = CompletableDeferred<Int>()
        harness.recoverBlock = { recovering.await() }

        harness.controller.recoverDrafts()
        runCurrent()
        harness.controller.recoverDrafts()
        runCurrent()
        recovering.complete(2)
        advanceUntilIdle()

        assertEquals(1, harness.recoverCalls)
        assertEquals(buildRecoveredNotice(2), harness.controller.state.notice)

        val nothing = FakeAudioHarness(this)
        nothing.controller.recoverDrafts()
        advanceUntilIdle()
        assertEquals(null, nothing.controller.state.notice)
    }

    fun recoveryThatEndsDuringATakeShowsItsNoticeAfterTheTake() = runTest {
        val harness = FakeAudioHarness(this)
        val recovering = CompletableDeferred<Int>()
        harness.recoverBlock = { recovering.await() }
        harness.controller.recoverDrafts()
        runCurrent()
        harness.controller.startRecording(TrackSlot.A)
        runCurrent()

        recovering.complete(1)
        runCurrent()

        val noticeDuringTake = harness.controller.state.notice
        harness.controller.interruptRecording()
        advanceUntilIdle()
        assertEquals(null, noticeDuringTake)
        assertEquals("$RECORDING_INTERRUPTED_NOTICE ${buildRecoveredNotice(1)}", harness.controller.state.notice)
    }

    fun metronomeSettingsLoadAtStartAndSaveOnChange() = runTest {
        val harness = FakeAudioHarness(this, metronome = MetronomeSettings(bpm = 90))
        assertEquals(90, harness.controller.state.metronome.bpm)

        harness.controller.updateMetronome(MetronomeSettings(bpm = 100))

        assertEquals(100, harness.controller.state.metronome.bpm)
        assertEquals(listOf(MetronomeSettings(bpm = 100)), harness.savedMetronome)
        harness.controller.close()
    }

    fun metronomeTakeUsesTheSettingsSavedWithoutAPreviewAndFreezesThem() = runTest {
        val settings = MetronomeSettings(useForRecording = true, bpm = 100, beatsPerBar = 3, clickOn = false)
        val harness = FakeAudioHarness(this)
        harness.controller.updateMetronome(settings)
        assertEquals(listOf(settings), harness.savedMetronome)
        harness.now = 5_000_000_000
        harness.anchoredRecordBlock = { _, shouldStop, _, anchor ->
            checkNotNull(anchor).stamp.complete(CaptureStamp(48_000, FrameTime(0, 4_900_000_000), measured = true))
            while (!shouldStop()) delay(10)
            RecordedTake(PcmClip(ShortArray(200_000), 48_000), TakeStopReason.Requested, null)
        }

        harness.controller.startRecording(TrackSlot.A)
        assertEquals(PreviewPhase.Recording(TrackSlot.A, 0, settings, null), harness.controller.state.phase)
        runCurrent()
        assertEquals(5_150_000_000L, (harness.controller.state.phase as PreviewPhase.Recording).countInStartNanos)
        harness.controller.updateMetronome(settings.copy(bpm = 90))

        assertEquals(settings, harness.controller.state.metronome)
        assertEquals(settings, (harness.controller.state.phase as PreviewPhase.Recording).metronome)
        harness.controller.stopRecording()
        advanceUntilIdle()
        assertEquals(1, harness.savedRecordings.size)
        harness.controller.close()
    }

    fun takeWithoutMetronomePassesNoAnchor() = runTest {
        val harness = FakeAudioHarness(this)

        harness.controller.startRecording(TrackSlot.A)
        runCurrent()
        harness.controller.stopRecording()
        advanceUntilIdle()

        assertEquals(listOf<TakeAnchor?>(null), harness.receivedAnchors)
        harness.controller.close()
    }

    fun stopWhilePreparingSavesNothing() = runTest {
        val harness = FakeAudioHarness(this, metronome = MetronomeSettings(useForRecording = true, clickOn = false))
        harness.controller.selectFile(TrackSlot.A) { buildAudio("a.wav") }
        runCurrent()
        harness.anchoredRecordBlock = { _, shouldStop, _, _ ->
            while (!shouldStop()) delay(10)
            RecordedTake(PcmClip(ShortArray(0), 48_000), TakeStopReason.Requested, null)
        }

        harness.controller.startRecording(TrackSlot.A)
        runCurrent()
        harness.controller.stopRecording()
        advanceUntilIdle()

        assertEquals(0, harness.savedRecordings.size)
        assertEquals("a.wav", harness.controller.state.trackA?.name)
        assertEquals(PreviewPhase.Idle, harness.controller.state.phase)
        harness.controller.close()
    }

    fun standaloneMetronomeWithClicksRestartsOnChangeAndStopsWithStop() = runTest {
        val harness = FakeAudioHarness(this)

        harness.controller.startMetronome()
        assertEquals(PreviewPhase.Metronome(null), harness.controller.state.phase)
        runCurrent()
        harness.clickStarts.single()(700)
        runCurrent()
        assertEquals(PreviewPhase.Metronome(700), harness.controller.state.phase)
        harness.controller.updateMetronome(MetronomeSettings(bpm = 90))

        assertEquals(listOf(MetronomeSettings(bpm = 90)), harness.restartCalls)
        assertEquals(PreviewPhase.Metronome(null), harness.controller.state.phase)
        assertEquals(1, harness.savedMetronome.size)
        assertFalse(harness.clickRecording.single())
        harness.controller.stop()
        assertTrue(harness.clickStops.single()())
        assertEquals(PreviewPhase.Idle, harness.controller.state.phase)
        advanceUntilIdle()
        harness.controller.close()
    }

    fun standaloneMetronomeWithoutClicksUsesTheLead() = runTest {
        val settings = MetronomeSettings(clickOn = false)
        val harness = FakeAudioHarness(this, metronome = settings)
        harness.now = 1_000_000_000

        harness.controller.startMetronome()
        assertEquals(PreviewPhase.Metronome(1_150_000_000), harness.controller.state.phase)
        harness.now = 3_000_000_000
        harness.controller.updateMetronome(settings)

        assertEquals(PreviewPhase.Metronome(3_150_000_000), harness.controller.state.phase)
        runCurrent()
        assertTrue(harness.clickStops.isEmpty())
        harness.controller.close()
    }

    fun turningClicksOnWhileRunningStartsAClickTrack() = runTest {
        val harness = FakeAudioHarness(this, metronome = MetronomeSettings(clickOn = false))
        harness.controller.startMetronome()

        harness.controller.updateMetronome(MetronomeSettings(clickOn = true))
        runCurrent()

        assertEquals(1, harness.clickStops.size)
        assertEquals(PreviewPhase.Metronome(null), harness.controller.state.phase)
        harness.controller.stop()
        advanceUntilIdle()
        harness.controller.close()
    }

    fun turningClicksOffWhileRunningStopsTheClickTrack() = runTest {
        val harness = FakeAudioHarness(this)
        harness.now = 1_000_000_000
        harness.controller.startMetronome()
        runCurrent()
        harness.clickStarts.single()(700)
        runCurrent()

        harness.controller.updateMetronome(MetronomeSettings(clickOn = false))
        assertTrue(harness.clickStops.single()())
        assertEquals(PreviewPhase.Metronome(1_150_000_000), harness.controller.state.phase)
        harness.clickStarts.single()(900)
        runCurrent()

        assertEquals(PreviewPhase.Metronome(1_150_000_000), harness.controller.state.phase)
        advanceUntilIdle()
        harness.controller.close()
    }

    fun standaloneMetronomeKeepsShowingBeatsAfterItsClickTrackFails() = runTest {
        val harness = FakeAudioHarness(this)
        harness.clickFailure = IllegalStateException("이 기기에서 클릭음을 재생할 수 없습니다.")
        harness.now = 1_000_000_000
        harness.controller.startMetronome()
        runCurrent()
        assertEquals(PreviewPhase.Metronome(1_150_000_000), harness.controller.state.phase)

        harness.now = 2_000_000_000
        harness.controller.updateMetronome(MetronomeSettings(bpm = 90))

        assertEquals(PreviewPhase.Metronome(2_150_000_000), harness.controller.state.phase)
        assertTrue(harness.restartCalls.isEmpty())
        harness.controller.stop()
        harness.controller.close()
    }

    fun closeStopsARunningMetronome() = runTest {
        val harness = FakeAudioHarness(this)
        harness.controller.startMetronome()
        runCurrent()

        harness.controller.close()

        assertTrue(harness.clickStops.single()())
    }

    fun metronomeBlocksOtherControls() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        harness.controller.startMetronome()

        harness.controller.selectFile(TrackSlot.A) { error("Must not load while the metronome runs") }
        harness.controller.startRecording(TrackSlot.A)
        harness.controller.play()
        harness.controller.updateSettings(MixSettings(volumeA = 0f))
        runCurrent()

        assertEquals(PreviewPhase.Metronome(null), harness.controller.state.phase)
        assertTrue(harness.renderRequests.isEmpty())
        assertTrue(harness.receivedAnchors.isEmpty())
        assertEquals(MixSettings(), harness.controller.state.settings)
        assertEquals("a.wav", harness.controller.state.trackA?.name)
        harness.controller.stop()
        advanceUntilIdle()
        harness.controller.close()
    }

    fun exportedMixHoldsThePreviewedSamplesAtTheHigherRate() = runTest {
        val harness = FakeAudioHarness(this)
        harness.useRealMixing()
        val a = LoadedAudioFile("a.wav", PcmClip(ShortArray(4_410) { (it * 7 % 2_000 - 1_000).toShort() }, 44_100))
        val b = LoadedAudioFile("b.wav", PcmClip(ShortArray(4_800) { (it * 13 % 3_000 - 1_500).toShort() }, 48_000))
        harness.selectPair(a, b)
        val settings = MixSettings(volumeA = 0.8f, volumeB = 0.6f, offsetMs = 12)
        harness.controller.updateSettings(settings)

        harness.controller.exportMix()
        advanceUntilIdle()

        val (name, wav) = harness.savedRecordings.single()
        assertEquals("HarmonySyncer-Mix-20261026-153012.wav", name)
        val saved = readWavPcm16(wav)
        assertEquals(48_000, saved.sampleRate)
        assertContentEquals(preparePreview(a.clip, b.clip, settings).samples, saved.samples)
        val state = harness.controller.state
        assertEquals(MIX_EXPORTED_NOTICE, state.notice)
        assertEquals(PreviewPhase.Idle, state.phase)
        assertEquals("a.wav", state.trackA?.name)
        assertEquals("b.wav", state.trackB?.name)
        assertEquals(settings, state.settings)

        harness.controller.play()
        advanceUntilIdle()
        assertContentEquals(harness.playedClips.single().samples, saved.samples)
        harness.controller.close()
    }

    fun mixLongerThanSixtySecondsIsSavedWhole() = runTest {
        val harness = FakeAudioHarness(this)
        harness.useRealMixing()
        val frames = 60 * 48_000
        harness.selectPair(
            LoadedAudioFile("a.wav", PcmClip(ShortArray(frames) { 1_000 }, 48_000)),
            LoadedAudioFile("b.wav", PcmClip(ShortArray(frames) { 2_000 }, 48_000)),
        )
        harness.controller.updateSettings(MixSettings(offsetMs = 300))

        harness.controller.exportMix()
        advanceUntilIdle()

        val wav = harness.savedRecordings.single().second
        val dataBytes = (frames + 14_400) * Short.SIZE_BYTES
        assertEquals(dataBytes, decodeLittleEndianInt(wav, 40))
        assertEquals(44 + dataBytes, wav.size)
        assertEquals(1_000.toShort(), decodeLittleEndianShort(wav, wav.size - Short.SIZE_BYTES))
        harness.controller.close()
    }

    fun onlyMixesWithASampleCarryTheCreditNotice() = runTest {
        val harness = FakeAudioHarness(this)
        harness.sampleBlock = { buildAudio("soprano") to buildAudio("alto") }
        harness.controller.loadSample()
        runCurrent()
        harness.controller.exportMix()
        runCurrent()
        assertEquals("$MIX_EXPORTED_NOTICE $MIX_SAMPLE_CREDIT_NOTICE", harness.controller.state.notice)

        harness.controller.selectFile(TrackSlot.B) { buildAudio("mine.wav") }
        runCurrent()
        harness.controller.exportMix()
        runCurrent()
        assertEquals("$MIX_EXPORTED_NOTICE $MIX_SAMPLE_CREDIT_NOTICE", harness.controller.state.notice)

        harness.controller.selectFile(TrackSlot.A) { buildAudio("also-mine.wav") }
        runCurrent()
        harness.controller.exportMix()
        runCurrent()
        assertEquals(MIX_EXPORTED_NOTICE, harness.controller.state.notice)
        assertEquals(3, harness.savedRecordings.size)
        harness.controller.close()
    }

    fun mutedSampleAddsNoCreditNotice() = runTest {
        val harness = FakeAudioHarness(this)
        harness.sampleBlock = { buildAudio("soprano") to buildAudio("alto") }
        harness.controller.loadSample()
        runCurrent()
        harness.controller.selectFile(TrackSlot.B) { buildAudio("mine.wav") }
        runCurrent()
        harness.controller.updateSettings(MixSettings(volumeA = 0f))

        harness.controller.exportMix()
        runCurrent()

        assertEquals(MIX_EXPORTED_NOTICE, harness.controller.state.notice)
        harness.controller.close()
    }

    fun failedSaveExplainsItUnlocksAndPermitsAnotherAttempt() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        val settings = MixSettings(volumeA = 0.4f, volumeB = 0.9f, offsetMs = -50)
        harness.controller.updateSettings(settings)
        harness.saveBlock = { _, _ -> throw IllegalStateException("녹음 파일을 만들지 못했습니다.") }

        harness.controller.exportMix()
        runCurrent()
        assertEquals(MIX_EXPORT_FAILED_MESSAGE, harness.controller.state.error)
        assertEquals(null, harness.controller.state.notice)
        assertTrue(harness.controller.state.canEdit)
        assertEquals("a.wav", harness.controller.state.trackA?.name)
        assertEquals("b.wav", harness.controller.state.trackB?.name)
        assertEquals(settings, harness.controller.state.settings)

        harness.saveBlock = { name, wav -> harness.savedRecordings += name to wav }
        harness.controller.exportMix()
        runCurrent()
        assertEquals(1, harness.savedRecordings.size)
        assertEquals(null, harness.controller.state.error)
        harness.controller.close()
    }

    fun exportReservesControlsImmediatelyAndIgnoresRepeatedActions() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        val saving = harness.holdSaves()

        harness.controller.exportMix()
        assertEquals(PreviewPhase.Exporting, harness.controller.state.phase)
        assertFalse(harness.controller.state.canEdit)
        harness.controller.exportMix()
        harness.controller.play()
        harness.controller.startRecording(TrackSlot.A)
        harness.controller.selectFile(TrackSlot.B) { buildAudio("other.wav") }
        runCurrent()

        assertEquals(PreviewPhase.Exporting, harness.controller.state.phase)
        assertEquals(1, harness.renderRequests.size)
        assertEquals(0, harness.playedClips.size)
        assertEquals("b.wav", harness.controller.state.trackB?.name)
        saving.complete(Unit)
        runCurrent()
        assertEquals(1, harness.savedRecordings.size)
        assertEquals(PreviewPhase.Idle, harness.controller.state.phase)
        harness.controller.close()
    }

    fun stopDuringExportKeepsSaving() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        val saving = harness.holdSaves()
        harness.controller.exportMix()
        runCurrent()

        harness.controller.stop()
        runCurrent()
        assertEquals(PreviewPhase.Exporting, harness.controller.state.phase)

        saving.complete(Unit)
        runCurrent()
        assertEquals(1, harness.savedRecordings.size)
        assertEquals(MIX_EXPORTED_NOTICE, harness.controller.state.notice)
        assertEquals(PreviewPhase.Idle, harness.controller.state.phase)
        harness.controller.close()
    }

    fun closeWhileMixingCancelsTheExportBeforeItSaves() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        harness.renderBlock = { _, _, _ -> awaitCancellation() }
        harness.controller.exportMix()
        runCurrent()

        harness.controller.close()
        advanceUntilIdle()

        assertEquals(0, harness.savedRecordings.size)
    }

    fun closeAfterTheWriteStartsFinishesTheSaveAndLeavesTheClosedStateAlone() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        val saving = harness.holdSaves()
        harness.controller.exportMix()
        runCurrent()

        harness.controller.close()
        saving.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, harness.savedRecordings.size)
        assertEquals(null, harness.controller.state.notice)
        assertEquals(null, harness.controller.state.error)
        assertEquals(PreviewPhase.Idle, harness.controller.state.phase)
    }

    fun exportKeepsItsNormalizedClipsForTheNextPreview() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        harness.controller.exportMix()
        runCurrent()

        harness.controller.play()
        runCurrent()

        assertEquals(1, harness.normalizeCalls)
        assertEquals(2, harness.renderRequests.size)
        harness.controller.close()
    }

    fun recoveryNoticeDuringExportStaysWithTheSavedNotice() = runTest {
        val harness = FakeAudioHarness(this)
        harness.selectPair(buildAudio("a.wav"), buildAudio("b.wav"))
        val saving = harness.holdSaves()
        harness.controller.exportMix()
        runCurrent()

        harness.recoverBlock = { 1 }
        harness.controller.recoverDrafts()
        runCurrent()
        saving.complete(Unit)
        runCurrent()

        assertEquals("${buildRecoveredNotice(1)} $MIX_EXPORTED_NOTICE", harness.controller.state.notice)
        harness.controller.close()
    }

    fun recoveryThatEndsAfterTheExportKeepsTheSavedNotice() = runTest {
        val harness = FakeAudioHarness(this)
        harness.sampleBlock = { buildAudio("soprano") to buildAudio("alto") }
        harness.controller.loadSample()
        runCurrent()
        val recovering = CompletableDeferred<Int>()
        harness.recoverBlock = { recovering.await() }
        harness.controller.recoverDrafts()
        runCurrent()

        harness.controller.exportMix()
        runCurrent()
        assertEquals("$MIX_EXPORTED_NOTICE $MIX_SAMPLE_CREDIT_NOTICE", harness.controller.state.notice)
        recovering.complete(1)
        runCurrent()

        assertEquals(
            "$MIX_EXPORTED_NOTICE $MIX_SAMPLE_CREDIT_NOTICE ${buildRecoveredNotice(1)}",
            harness.controller.state.notice,
        )
        harness.controller.close()
    }
}
