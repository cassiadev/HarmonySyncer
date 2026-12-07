package com.cassiadev.harmonysyncer.audio

import com.cassiadev.harmonysyncer.tests.AudioPreviewSessionSuite
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AudioPreviewControllerTest {
    @Test fun `failed replacement keeps cached audio and adjustment settings`() =
        AudioPreviewSessionSuite.failedReplacementKeepsCachedAudioAndAdjustmentSettings()

    @Test fun `different rate M4A replacement permits play and resets only offset`() =
        AudioPreviewSessionSuite.differentRateM4aReplacementPermitsPlayAndResetsOnlyOffset()

    @Test fun `loading and playback reserve controls immediately and ignore repeated actions`() =
        AudioPreviewSessionSuite.loadingAndPlaybackReserveControlsImmediatelyAndIgnoreRepeatedActions()

    @Test fun `stop during rendering never sends canceled audio to playback`() =
        AudioPreviewSessionSuite.stopDuringRenderingNeverSendsCanceledAudioToPlayback()

    @Test fun `old playback finally cannot clear the next playback session`() =
        AudioPreviewSessionSuite.oldPlaybackFinallyCannotClearTheNextPlaybackSession()

    @Test fun `close cancels playback and closes its owned scope exactly once`() =
        AudioPreviewSessionSuite.closeCancelsPlaybackAndClosesItsOwnedScopeExactlyOnce()

    @Test fun `close cancels loading and prevents a late selection from changing state`() =
        AudioPreviewSessionSuite.closeCancelsLoadingAndPreventsALateSelectionFromChangingState()

    @Test fun `playback failure restores editing and permits another attempt`() =
        AudioPreviewSessionSuite.playbackFailureRestoresEditingAndPermitsAnotherAttempt()

    @Test fun `repeat previews reuse normalized clips until a file changes`() =
        AudioPreviewSessionSuite.repeatPreviewsReuseNormalizedClipsUntilAFileChanges()

    @Test fun `close drops the normalized clips`() = AudioPreviewSessionSuite.closeDropsTheNormalizedClips()
    @Test fun `normalization stopped before it finishes is not reused`() =
        AudioPreviewSessionSuite.normalizationStoppedBeforeItFinishesIsNotReused()

    @Test fun `phase tells loading, rendering and playback apart`() =
        AudioPreviewSessionSuite.phaseTellsLoadingRenderingAndPlaybackApart()

    @Test fun `stopping while a file loads keeps the load in progress`() =
        AudioPreviewSessionSuite.stoppingWhileAFileLoadsKeepsTheLoadInProgress()

    @Test fun `failed load records its slot until another action replaces the error`() =
        AudioPreviewSessionSuite.failedLoadRecordsItsSlotUntilAnotherActionReplacesTheError()

    @Test fun `settings and playback errors are not tied to a slot`() =
        AudioPreviewSessionSuite.settingsAndPlaybackErrorsAreNotTiedToASlot()

    @Test fun `sample fills both slots, resets only offset and marks the tracks`() =
        AudioPreviewSessionSuite.sampleFillsBothSlotsResetsOnlyOffsetAndMarksTheTracks()

    @Test fun `failed sample load keeps existing clips and is not tied to a slot`() =
        AudioPreviewSessionSuite.failedSampleLoadKeepsExistingClipsAndIsNotTiedToASlot()

    @Test fun `sample load ignores repeated and concurrent requests`() =
        AudioPreviewSessionSuite.sampleLoadIgnoresRepeatedAndConcurrentRequests()

    @Test fun `close during sample load prevents a late result`() =
        AudioPreviewSessionSuite.closeDuringSampleLoadPreventsALateResult()

    @Test fun `builds the recording name from slot and timestamp`() =
        AudioPreviewSessionSuite.buildsTheRecordingNameFromSlotAndTimestamp()

    @Test fun `recording fills the slot and resets the offset`() =
        AudioPreviewSessionSuite.recordingFillsTheSlotAndResetsTheOffset()

    @Test fun `progress updates the elapsed time`() = AudioPreviewSessionSuite.progressUpdatesTheElapsedTime()
    @Test fun `time limit and interruption leave a notice`() =
        AudioPreviewSessionSuite.timeLimitAndInterruptionLeaveANotice()

    @Test fun `the next edit clears the notice`() = AudioPreviewSessionSuite.nextEditClearsTheNotice()
    @Test fun `save failure keeps the take and wins over the notice`() =
        AudioPreviewSessionSuite.saveFailureKeepsTheTakeAndWinsOverTheNotice()

    @Test fun `successful save deletes the draft`() = AudioPreviewSessionSuite.successfulSaveDeletesTheDraft()
    @Test fun `empty take keeps the slot and skips saving`() = AudioPreviewSessionSuite.emptyTakeKeepsTheSlotAndSkipsSaving()
    @Test fun `stop during count-in discards the take`() = AudioPreviewSessionSuite.stopDuringCountInDiscardsTheTake()
    @Test fun `interruption during count-in also discards`() = AudioPreviewSessionSuite.interruptionDuringCountInAlsoDiscards()
    @Test fun `take as long as the count-in is saved`() = AudioPreviewSessionSuite.takeAsLongAsTheCountInIsSaved()
    @Test fun `recorder failure reports the message`() = AudioPreviewSessionSuite.recorderFailureReportsTheMessage()
    @Test fun `recorder failure keeps the slot it would have replaced`() =
        AudioPreviewSessionSuite.recorderFailureKeepsTheSlotItWouldHaveReplaced()

    @Test fun `denied microphone reports the message`() = AudioPreviewSessionSuite.deniedMicrophoneReportsTheMessage()
    @Test fun `editing is ignored while recording`() = AudioPreviewSessionSuite.editingIsIgnoredWhileRecording()
    @Test fun `stop requests during saving change nothing`() = AudioPreviewSessionSuite.stopRequestsDuringSavingChangeNothing()
    @Test fun `close while recording still saves without filling the slot`() =
        AudioPreviewSessionSuite.closeWhileRecordingStillSavesWithoutFillingTheSlot()

    @Test fun `recovery notice reports the count and ignores overlapping requests`() =
        AudioPreviewSessionSuite.recoveryNoticeReportsTheCountAndIgnoresOverlappingRequests()

    @Test fun `a recovery that ends during a take shows its notice after the take`() =
        AudioPreviewSessionSuite.recoveryThatEndsDuringATakeShowsItsNoticeAfterTheTake()

    @Test fun `metronome settings load at start and save on change`() =
        AudioPreviewSessionSuite.metronomeSettingsLoadAtStartAndSaveOnChange()

    @Test fun `metronome take uses the settings saved without a preview and freezes them`() =
        AudioPreviewSessionSuite.metronomeTakeUsesTheSettingsSavedWithoutAPreviewAndFreezesThem()

    @Test fun `take without metronome passes no anchor`() = AudioPreviewSessionSuite.takeWithoutMetronomePassesNoAnchor()
    @Test fun `stop while preparing saves nothing`() = AudioPreviewSessionSuite.stopWhilePreparingSavesNothing()
    @Test fun `standalone metronome with clicks restarts on change and stops with stop()`() =
        AudioPreviewSessionSuite.standaloneMetronomeWithClicksRestartsOnChangeAndStopsWithStop()

    @Test fun `standalone metronome without clicks uses the lead`() =
        AudioPreviewSessionSuite.standaloneMetronomeWithoutClicksUsesTheLead()

    @Test fun `turning clicks on while running starts a click track`() =
        AudioPreviewSessionSuite.turningClicksOnWhileRunningStartsAClickTrack()

    @Test fun `turning clicks off while running stops the click track`() =
        AudioPreviewSessionSuite.turningClicksOffWhileRunningStopsTheClickTrack()

    @Test fun `standalone metronome keeps showing beats after its click track fails`() =
        AudioPreviewSessionSuite.standaloneMetronomeKeepsShowingBeatsAfterItsClickTrackFails()

    @Test fun `close stops a running metronome`() = AudioPreviewSessionSuite.closeStopsARunningMetronome()
    @Test fun `metronome blocks other controls`() = AudioPreviewSessionSuite.metronomeBlocksOtherControls()
    @Test fun `exported mix holds the previewed samples at the higher rate`() =
        AudioPreviewSessionSuite.exportedMixHoldsThePreviewedSamplesAtTheHigherRate()

    @Test fun `a mix longer than sixty seconds is saved whole`() =
        AudioPreviewSessionSuite.mixLongerThanSixtySecondsIsSavedWhole()

    @Test fun `only mixes with a sample carry the credit notice`() =
        AudioPreviewSessionSuite.onlyMixesWithASampleCarryTheCreditNotice()

    @Test fun `a muted sample adds no credit notice`() = AudioPreviewSessionSuite.mutedSampleAddsNoCreditNotice()
    @Test fun `failed save explains it, unlocks and permits another attempt`() =
        AudioPreviewSessionSuite.failedSaveExplainsItUnlocksAndPermitsAnotherAttempt()

    @Test fun `export reserves controls immediately and ignores repeated actions`() =
        AudioPreviewSessionSuite.exportReservesControlsImmediatelyAndIgnoresRepeatedActions()

    @Test fun `stop during export keeps saving`() = AudioPreviewSessionSuite.stopDuringExportKeepsSaving()
    @Test fun `close while mixing cancels the export before it saves`() =
        AudioPreviewSessionSuite.closeWhileMixingCancelsTheExportBeforeItSaves()

    @Test fun `close after the write starts finishes the save and leaves the closed state alone`() =
        AudioPreviewSessionSuite.closeAfterTheWriteStartsFinishesTheSaveAndLeavesTheClosedStateAlone()

    @Test fun `export keeps its normalized clips for the next preview`() =
        AudioPreviewSessionSuite.exportKeepsItsNormalizedClipsForTheNextPreview()

    @Test fun `a recovery notice during export stays with the saved notice`() =
        AudioPreviewSessionSuite.recoveryNoticeDuringExportStaysWithTheSavedNotice()

    @Test fun `a recovery that ends after the export keeps the saved notice`() =
        AudioPreviewSessionSuite.recoveryThatEndsAfterTheExportKeepsTheSavedNotice()

    // Android/JVM-specific tests below (java.time formatting and JVM OutOfMemoryError handling).

    @Test
    fun `builds the recording name from slot and time`() {
        assertEquals(
            "HarmonySyncer-A-20261026-153012",
            buildRecordingBaseName(TrackSlot.A, formatFileTimestamp(LocalDateTime.of(2026, 10, 26, 15, 30, 12))),
        )
    }

    @Test
    fun `running out of memory while mixing explains it and keeps both files`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var renderBlock: suspend (PcmClip, PcmClip, MixSettings) -> PcmClip = { _, _, _ -> throw OutOfMemoryError() }
        val played = mutableListOf<PcmClip>()
        val controller = AudioPreviewController(
            scope = CoroutineScope(SupervisorJob() + dispatcher),
            ioDispatcher = dispatcher,
            renderDispatcher = dispatcher,
            loadFile = { error("unused") },
            render = { a, b, s -> renderBlock(a, b, s) },
            playPreview = { played += it },
            stopPlayback = {},
            closePlayback = {},
            fileTimestamp = { "20261026-153012" },
        )
        controller.selectFile(TrackSlot.A) { LoadedAudioFile("a.wav", PcmClip(shortArrayOf(1), 48_000)) }
        runCurrent()
        controller.selectFile(TrackSlot.B) { LoadedAudioFile("b.wav", PcmClip(shortArrayOf(2), 48_000)) }
        runCurrent()

        controller.play()
        runCurrent()
        assertEquals("메모리가 부족해 두 음성을 합치지 못했습니다. 더 짧은 파일로 다시 시도해 주세요.", controller.state.error)
        assertTrue(controller.state.canEdit)
        assertEquals("a.wav", controller.state.trackA?.name)
        assertEquals("b.wav", controller.state.trackB?.name)
        assertEquals(0, played.size)

        renderBlock = { a, _, _ -> a }
        controller.play()
        runCurrent()
        assertEquals(1, played.size)
        controller.close()
    }

    @Test
    fun `running out of memory while encoding explains it and saves nothing`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        var encodeBlock: (PcmClip) -> ByteArray = { throw OutOfMemoryError() }
        var renderBlock: suspend (PcmClip, PcmClip, MixSettings) -> PcmClip = { a, _, _ -> a }
        var saved = 0
        val controller = AudioPreviewController(
            scope = CoroutineScope(SupervisorJob() + dispatcher),
            ioDispatcher = dispatcher,
            renderDispatcher = dispatcher,
            loadFile = { error("unused") },
            render = { a, b, s -> renderBlock(a, b, s) },
            playPreview = {},
            stopPlayback = {},
            closePlayback = {},
            encodeWav = { encodeBlock(it) },
            saveRecording = { _, _ -> saved++ },
            fileTimestamp = { "20261026-153012" },
        )
        controller.selectFile(TrackSlot.A) { LoadedAudioFile("a.wav", PcmClip(shortArrayOf(1), 48_000)) }
        runCurrent()
        controller.selectFile(TrackSlot.B) { LoadedAudioFile("b.wav", PcmClip(shortArrayOf(2), 48_000)) }
        runCurrent()

        controller.exportMix()
        runCurrent()
        assertEquals(MIX_EXPORT_OUT_OF_MEMORY_MESSAGE, controller.state.error)
        assertTrue(controller.state.canEdit)

        encodeBlock = ::encodeWavPcm16
        renderBlock = { _, _, _ -> throw OutOfMemoryError() }
        controller.exportMix()
        assertEquals(null, controller.state.error)
        runCurrent()
        assertEquals(MIX_EXPORT_OUT_OF_MEMORY_MESSAGE, controller.state.error)
        assertTrue(controller.state.canEdit)
        assertEquals(0, saved)
        controller.close()
    }
}
