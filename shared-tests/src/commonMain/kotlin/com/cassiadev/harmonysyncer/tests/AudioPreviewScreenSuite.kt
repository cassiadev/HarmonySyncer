package com.cassiadev.harmonysyncer.tests

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.cassiadev.harmonysyncer.audio.AUDIO_TOO_LONG_MESSAGE
import com.cassiadev.harmonysyncer.audio.ClipInfo
import com.cassiadev.harmonysyncer.audio.MetronomeSettings
import com.cassiadev.harmonysyncer.audio.MixSettings
import com.cassiadev.harmonysyncer.audio.PreviewPhase
import com.cassiadev.harmonysyncer.audio.PreviewUiState
import com.cassiadev.harmonysyncer.audio.RECORDING_INTERRUPTED_NOTICE
import com.cassiadev.harmonysyncer.audio.TrackSlot
import com.cassiadev.harmonysyncer.resources.Res
import com.cassiadev.harmonysyncer.resources.click_hint
import com.cassiadev.harmonysyncer.resources.click_hint_ios
import com.cassiadev.harmonysyncer.ui.AudioPreviewScreen
import com.cassiadev.harmonysyncer.ui.AudioPreviewTags
import com.cassiadev.harmonysyncer.ui.BeatsPerBarChoice
import com.cassiadev.harmonysyncer.ui.MetronomePreviewControls
import com.cassiadev.harmonysyncer.ui.theme.HarmonySyncerTheme
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.jetbrains.compose.resources.StringResource

@OptIn(ExperimentalTestApi::class)
object AudioPreviewScreenSuite {
    val tests: List<NamedTest> = listOf(
        NamedTest("startLayoutUntilBothFilesThenReadyLayout", ::startLayoutUntilBothFilesThenReadyLayout),
        NamedTest("loadingMarksOnlyThatCardAndExplainsTheLock", ::loadingMarksOnlyThatCardAndExplainsTheLock),
        NamedTest("renderingAndPlayingShareTheStopButtonAndLockNotice", ::renderingAndPlayingShareTheStopButtonAndLockNotice),
        NamedTest("failedLoadIsShownOnThatCardWithKeptNotice", ::failedLoadIsShownOnThatCardWithKeptNotice),
        NamedTest("firstFailedSelectionHasNoKeptNotice", ::firstFailedSelectionHasNoKeptNotice),
        NamedTest("playbackErrorIsShownOnceAboveTheButton", ::playbackErrorIsShownOnceAboveTheButton),
        NamedTest("volumeAndTimingAreUsedOnNextPlayAndPlaybackLocksEditing", ::volumeAndTimingAreUsedOnNextPlayAndPlaybackLocksEditing),
        NamedTest("timingSheetResetsOffset", ::timingSheetResetsOffset),
        NamedTest("appNameIsReadAsHarmonySyncerInKorean", ::appNameIsReadAsHarmonySyncerInKorean),
        NamedTest("timingRowShowsTogetherForZero", ::timingRowShowsTogetherForZero),
        NamedTest("changeButtonsNameTheirSlot", ::changeButtonsNameTheirSlot),
        NamedTest("longFileNameKeepsChangeButtonVisible", ::longFileNameKeepsChangeButtonVisible),
        NamedTest("differentRateM4aCanPlayWithWav", ::differentRateM4aCanPlayWithWav),
        NamedTest("sampleLinkOnlyOnStartLayoutAndCreditOnlyForSamples", ::sampleLinkOnlyOnStartLayoutAndCreditOnlyForSamples),
        NamedTest("sampleLoadingMarksBothCards", ::sampleLoadingMarksBothCards),
        NamedTest("timingSheetContentScrolls", ::timingSheetContentScrolls),
        NamedTest("timingSheetClosesWhenEditingLocksOrFilesGo", ::timingSheetClosesWhenEditingLocksOrFilesGo),
        NamedTest("creditSurvivesMissingBrowserAndSaysWhatItOpens", ::creditSurvivesMissingBrowserAndSaysWhatItOpens),
        NamedTest("titlesAreHeadingsAndRenderingButtonSaysItStops", ::titlesAreHeadingsAndRenderingButtonSaysItStops),
        NamedTest("recordButtonsAppearWithAMicrophone", ::recordButtonsAppearWithAMicrophone),
        NamedTest("recordButtonsHideWithoutAMicrophone", ::recordButtonsHideWithoutAMicrophone),
        NamedTest("recordingCardShowsTimeAndStop", ::recordingCardShowsTimeAndStop),
        NamedTest("savingShowsItsStatus", ::savingShowsItsStatus),
        NamedTest("noticeIsShown", ::noticeIsShown),
        NamedTest("recordingStatusIsNotAnnouncedEverySecond", ::recordingStatusIsNotAnnouncedEverySecond),
        NamedTest("noticeIsAnnounced", ::noticeIsAnnounced),
        NamedTest("metronomeRowShowsSettingsAndOpensTheSheet", ::metronomeRowShowsSettingsAndOpensTheSheet),
        NamedTest("metronomeSheetShowsIosClickHintWhenConfigured", ::metronomeSheetShowsIosClickHintWhenConfigured),
        NamedTest("metronomeRowLocksWhileBusy", ::metronomeRowLocksWhileBusy),
        NamedTest("bpmButtonsStopAtTheRangeEnds", ::bpmButtonsStopAtTheRangeEnds),
        NamedTest("bpmButtonsReadTheValue", ::bpmButtonsReadTheValue),
        NamedTest("beatsPerBarOptionsFitALargeFontOnANarrowSheet", ::beatsPerBarOptionsFitALargeFontOnANarrowSheet),
        NamedTest("previewButtonStartsAndStopsTheMetronome", ::previewButtonStartsAndStopsTheMetronome),
        NamedTest("previewButtonSitsBesideTheBeatIndicatorsWhenThereIsRoom", ::previewButtonSitsBesideTheBeatIndicatorsWhenThereIsRoom),
        NamedTest("previewButtonWrapsAndBothLabelsFitAtLargeFontOnANarrowSheet", ::previewButtonWrapsAndBothLabelsFitAtLargeFontOnANarrowSheet),
        NamedTest("dismissingTheSheetStopsTheMetronome", ::dismissingTheSheetStopsTheMetronome),
        NamedTest("recordingCardShowsPreparingThenCountIn", ::recordingCardShowsPreparingThenCountIn),
        NamedTest("recordingWithoutMetronomeHasNoBeats", ::recordingWithoutMetronomeHasNoBeats),
        NamedTest("exportButtonReplacesTheSampleLinkOnceBothFilesAreChosen", ::exportButtonReplacesTheSampleLinkOnceBothFilesAreChosen),
        NamedTest("exportingShowsItsStatusAndLocksControls", ::exportingShowsItsStatusAndLocksControls),
        NamedTest("darkThemeRendersReadyControls", ::darkThemeRendersReadyControls),
    )

    fun startLayoutUntilBothFilesThenReadyLayout() = runSharedComposeUiTest {
        val state = show(buildReadyState().copy(trackB = null))
        onNodeWithText("음성 B 추가").assertExists()
        onNodeWithText("1/2개 선택됨").assertExists()
        onNodeWithTag(AudioPreviewTags.PLAY).assertIsNotEnabled()
            .assertTextEquals("두 파일을 고르면 들을 수 있습니다")
        onNodeWithText("WAV · M4A · 각 60초 이하").performScrollTo().assertExists()

        state.value = buildReadyState()

        onNodeWithText("함께 들을 준비가 됐습니다").assertExists()
        onNodeWithTag(AudioPreviewTags.PLAY).assertIsEnabled().assertTextContains("합쳐 듣기")
        onNodeWithText("준비됐습니다.").assertExists()
    }

    fun loadingMarksOnlyThatCardAndExplainsTheLock() = runSharedComposeUiTest {
        show(buildReadyState().copy(phase = PreviewPhase.Loading(TrackSlot.B)))
        onNodeWithText("음성 B 파일을 읽는 중입니다…").assertExists()
        onNode(hasText("읽는 중…") and hasAnyAncestor(hasTestTag(AudioPreviewTags.CARD_B))).assertExists()
        onNode(hasText("읽는 중…") and hasAnyAncestor(hasTestTag(AudioPreviewTags.CARD_A)))
            .assertDoesNotExist()
        onNodeWithTag(AudioPreviewTags.SELECT_A).assertIsNotEnabled()
        onNodeWithTag(AudioPreviewTags.PLAY).assertIsNotEnabled()
        onNodeWithText(LOCK_NOTICE).assertDoesNotExist()
    }

    fun renderingAndPlayingShareTheStopButtonAndLockNotice() = runSharedComposeUiTest {
        val state = show(buildReadyState())
        for ((phase, status, button) in listOf(
            Triple(PreviewPhase.Rendering, "두 음성을 합치는 중입니다…", "합치는 중…"),
            Triple(PreviewPhase.Playing, "합쳐 듣는 중입니다.", "정지"),
        )) {
            state.value = buildReadyState().copy(phase = phase)
            onNodeWithText(status).assertExists()
            onNodeWithTag(AudioPreviewTags.STOP).assertIsEnabled().assertTextContains(button)
            onNodeWithTag(AudioPreviewTags.PLAY).assertDoesNotExist()
            onNodeWithText(LOCK_NOTICE).assertExists()
            onNodeWithTag(AudioPreviewTags.VOLUME_B).assertIsNotEnabled()
            onNodeWithTag(AudioPreviewTags.TIMING).assertIsNotEnabled()
            onNodeWithTag(AudioPreviewTags.SELECT_B).assertIsNotEnabled()
        }
    }

    fun failedLoadIsShownOnThatCardWithKeptNotice() = runSharedComposeUiTest {
        show(buildReadyState().copy(error = AUDIO_TOO_LONG_MESSAGE, failedSlot = TrackSlot.B))
        onNode(hasText(AUDIO_TOO_LONG_MESSAGE) and hasAnyAncestor(hasTestTag(AudioPreviewTags.CARD_B)))
            .assertExists()
        onAllNodesWithText(AUDIO_TOO_LONG_MESSAGE).assertCountEquals(1)
        onNodeWithText(KEPT_NOTICE).assertExists()
    }

    fun firstFailedSelectionHasNoKeptNotice() = runSharedComposeUiTest {
        show(PreviewUiState(error = AUDIO_TOO_LONG_MESSAGE, failedSlot = TrackSlot.A))
        onNode(hasText(AUDIO_TOO_LONG_MESSAGE) and hasAnyAncestor(hasTestTag(AudioPreviewTags.CARD_A)))
            .assertExists()
        onNodeWithText(KEPT_NOTICE).assertDoesNotExist()
    }

    fun playbackErrorIsShownOnceAboveTheButton() = runSharedComposeUiTest {
        val message = "이 기기에서 미리 듣기를 재생할 수 없습니다."
        show(buildReadyState().copy(error = message))
        onAllNodesWithText(message).assertCountEquals(1)
        onNode(hasText(message) and hasAnyAncestor(hasTestTag(AudioPreviewTags.CARD_A))).assertDoesNotExist()
        onNodeWithText(KEPT_NOTICE).assertDoesNotExist()
    }

    fun volumeAndTimingAreUsedOnNextPlayAndPlaybackLocksEditing() = runSharedComposeUiTest {
        var state by mutableStateOf(buildReadyState())
        var playedSettings: MixSettings? = null
        var stopped = false
        setContent {
            HarmonySyncerTheme {
                AudioPreviewScreen(
                    state = state,
                    onSelectA = {}, onSelectB = {},
                    onSettingsChange = { state = state.copy(settings = it) },
                    onPlay = { playedSettings = state.settings; state = state.copy(phase = PreviewPhase.Playing) },
                    onStop = { stopped = true; state = state.copy(phase = PreviewPhase.Idle) },
                    onLoadSample = {},
                )
            }
        }
        onNodeWithContentDescription("B 음량").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        onNodeWithTag(AudioPreviewTags.TIMING).performScrollTo().performClick()
        onNodeWithContentDescription("B 추가 이동")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(100f) }
        onNodeWithContentDescription("B 추가 이동").assert(hasStateDescription("+100 ms"))
        dismissModalSheet()

        onNodeWithContentDescription("B 추가 이동").assertDoesNotExist()
        onNodeWithTag(AudioPreviewTags.TIMING).assertTextContains("+100 ms")
        onNodeWithContentDescription("B 음량").assert(hasStateDescription("0%"))
        onNodeWithTag(AudioPreviewTags.PLAY).performScrollTo().performClick()
        runOnIdle { assertEquals(MixSettings(volumeB = 0f, offsetMs = 100), playedSettings) }

        onNodeWithTag(AudioPreviewTags.SELECT_A).assertIsNotEnabled()
        onNodeWithTag(AudioPreviewTags.VOLUME_B).assertIsNotEnabled()
        onNodeWithTag(AudioPreviewTags.TIMING).assertIsNotEnabled()
        onNodeWithTag(AudioPreviewTags.STOP).assertIsEnabled().performClick()
        onNodeWithTag(AudioPreviewTags.SELECT_A).assertIsEnabled()
        onNodeWithTag(AudioPreviewTags.PLAY).assertIsEnabled()
        runOnIdle { assertTrue(stopped) }
    }

    fun timingSheetResetsOffset() = runSharedComposeUiTest {
        var changed: MixSettings? = null
        val state = show(buildReadyState().copy(settings = MixSettings(offsetMs = 50)), onSettingsChange = { changed = it })
        onNodeWithTag(AudioPreviewTags.TIMING).performScrollTo().performClick()
        onNodeWithText("0으로").assertIsEnabled().performClick()
        runOnIdle { assertEquals(MixSettings(offsetMs = 0), changed) }

        state.value = buildReadyState()

        onNodeWithText("0으로").assertIsNotEnabled()
    }

    fun appNameIsReadAsHarmonySyncerInKorean() = runSharedComposeUiTest {
        show(PreviewUiState())
        // TTS otherwise guesses "Syncer" as "신서".
        onNodeWithText("HarmonySyncer").assert(hasContentDescription("하모니싱커"))
    }

    fun timingRowShowsTogetherForZero() = runSharedComposeUiTest {
        show(buildReadyState())
        onNodeWithTag(AudioPreviewTags.TIMING).assertTextContains("동시")
    }

    fun changeButtonsNameTheirSlot() = runSharedComposeUiTest {
        val state = show(buildReadyState())
        onNodeWithContentDescription("음성 A 변경").assertHasClickAction()
        onNodeWithContentDescription("음성 B 변경").assertHasClickAction()

        state.value = PreviewUiState()

        onNodeWithContentDescription("음성 A 파일 선택").assertHasClickAction()
    }

    fun longFileNameKeepsChangeButtonVisible() = runSharedComposeUiTest {
        show(buildReadyState().copy(trackA = ClipInfo("가".repeat(80) + ".wav", 48_000, 48_000)))
        onNodeWithTag(AudioPreviewTags.SELECT_A).assertIsDisplayed()
    }

    fun differentRateM4aCanPlayWithWav() = runSharedComposeUiTest {
        show(buildReadyState().copy(trackB = ClipInfo("B.m4a", 44_100, 44_100)))
        onNodeWithTag(AudioPreviewTags.SELECT_B).assertIsEnabled()
        onNodeWithTag(AudioPreviewTags.PLAY).assertIsEnabled()
    }

    fun sampleLinkOnlyOnStartLayoutAndCreditOnlyForSamples() = runSharedComposeUiTest {
        var sampleRequests = 0
        val state = show(PreviewUiState(), onLoadSample = { sampleRequests++ })
        onNodeWithTag(AudioPreviewTags.SAMPLE).performScrollTo().performClick()
        runOnIdle { assertEquals(1, sampleRequests) }
        onNodeWithTag(AudioPreviewTags.CREDIT).assertDoesNotExist()

        state.value = buildReadyState().copy(
            trackA = ClipInfo("Locus iste · 소프라노", 48_000, 384_000, isSample = true),
        )

        onNodeWithTag(AudioPreviewTags.SAMPLE).assertDoesNotExist()
        onNodeWithTag(AudioPreviewTags.CREDIT)
            .assertTextEquals("샘플: 브루크너 「Locus iste」 · Dagstuhl ChoirSet · CC BY 4.0")
            .assertHasClickAction()
    }

    fun sampleLoadingMarksBothCards() = runSharedComposeUiTest {
        show(PreviewUiState(phase = PreviewPhase.LoadingSample))
        onNodeWithText("샘플을 불러오는 중입니다…").assertExists()
        onAllNodesWithText("읽는 중…").assertCountEquals(2)
        onNodeWithTag(AudioPreviewTags.SAMPLE).assertIsNotEnabled()
    }

    fun timingSheetContentScrolls() = runSharedComposeUiTest {
        show(buildReadyState())
        onNodeWithTag(AudioPreviewTags.TIMING).performScrollTo().performClick()
        // Landscape with a large font is taller than the screen; the reset and hint must stay reachable.
        onNode(hasScrollAction() and hasAnyDescendant(hasText("0으로"))).assertExists()
    }

    fun timingSheetClosesWhenEditingLocksOrFilesGo() = runSharedComposeUiTest {
        val state = show(buildReadyState())
        onNodeWithTag(AudioPreviewTags.TIMING).performScrollTo().performClick()
        onNodeWithTag(AudioPreviewTags.OFFSET).assertExists()

        state.value = buildReadyState().copy(phase = PreviewPhase.Playing)
        onNodeWithTag(AudioPreviewTags.OFFSET).assertDoesNotExist()
        state.value = buildReadyState()
        onNodeWithTag(AudioPreviewTags.OFFSET).assertDoesNotExist()

        onNodeWithTag(AudioPreviewTags.TIMING).performScrollTo().performClick()
        // Process death restores the flag while the controller starts with no files.
        state.value = PreviewUiState()
        onNodeWithTag(AudioPreviewTags.OFFSET).assertDoesNotExist()
    }

    fun creditSurvivesMissingBrowserAndSaysWhatItOpens() = runSharedComposeUiTest {
        var attempts = 0
        setContent {
            val failing = object : UriHandler {
                override fun openUri(uri: String) {
                    attempts++
                    throw IllegalArgumentException("No activity can open $uri")
                }
            }
            CompositionLocalProvider(LocalUriHandler provides failing) {
                HarmonySyncerTheme {
                    AudioPreviewScreen(
                        buildReadyState().copy(trackA = ClipInfo("Locus iste · 소프라노", 48_000, 384_000, isSample = true)),
                        onSelectA = {}, onSelectB = {}, onSettingsChange = {}, onPlay = {}, onStop = {},
                        onLoadSample = {},
                    )
                }
            }
        }
        onNodeWithTag(AudioPreviewTags.CREDIT).assert(hasClickLabel("데이터셋 페이지 열기")).performClick()
        runOnIdle { assertEquals(1, attempts) }
        onNodeWithTag(AudioPreviewTags.CREDIT).assertExists()
    }

    fun titlesAreHeadingsAndRenderingButtonSaysItStops() = runSharedComposeUiTest {
        val state = show(PreviewUiState())
        onNodeWithText("두 음성을 함께 들어보세요").assert(isHeading())

        state.value = buildReadyState()
        onNodeWithText("함께 들을 준비가 됐습니다").assert(isHeading())
        onNodeWithText("음량").assert(isHeading())
        onNodeWithTag(AudioPreviewTags.TIMING).performScrollTo().performClick()
        onNode(hasText("타이밍 맞추기") and isHeading()).assertExists()
        dismissModalSheet()

        state.value = buildReadyState().copy(phase = PreviewPhase.Rendering)
        onNodeWithTag(AudioPreviewTags.STOP).assert(hasClickLabel("정지"))
    }

    fun recordButtonsAppearWithAMicrophone() = runSharedComposeUiTest {
        val recorded = mutableListOf<TrackSlot>()
        show(buildReadyState().copy(trackB = null), canRecord = true, onRecord = { recorded += it })

        onNodeWithContentDescription("음성 A 녹음").assertIsEnabled()
        onNodeWithContentDescription("음성 B 녹음").performScrollTo().performClick()

        assertEquals(listOf(TrackSlot.B), recorded)
    }

    fun recordButtonsHideWithoutAMicrophone() = runSharedComposeUiTest {
        show(buildReadyState(), canRecord = false)

        onNodeWithContentDescription("음성 A 녹음").assertDoesNotExist()
        onNodeWithContentDescription("음성 B 녹음").assertDoesNotExist()
    }

    fun recordingCardShowsTimeAndStop() = runSharedComposeUiTest {
        var stops = 0
        show(
            buildReadyState().copy(phase = PreviewPhase.Recording(TrackSlot.A, 12_400)),
            canRecord = true,
            onStopRecording = { stops++ },
        )

        onNodeWithTag(AudioPreviewTags.RECORDING_TIME).assertTextEquals("0:12")
        onNodeWithContentDescription("음성 A 녹음").assertDoesNotExist()
        onNodeWithText("음성 A를 녹음하는 중입니다 · 0:12").assertExists()
        onNodeWithContentDescription("음성 B 녹음").assertIsNotEnabled()
        onNodeWithTag(AudioPreviewTags.SELECT_B).assertIsNotEnabled()
        onNodeWithText(RECORDING_LOCK_NOTICE).performScrollTo().assertExists()
        onNodeWithContentDescription("녹음 정지").performScrollTo().performClick()
        assertEquals(1, stops)
    }

    fun savingShowsItsStatus() = runSharedComposeUiTest {
        show(buildReadyState().copy(phase = PreviewPhase.SavingRecording(TrackSlot.B)), canRecord = true)

        onNodeWithText("녹음을 저장하는 중입니다…").assertExists()
        onNode(hasText("저장하는 중…") and hasAnyAncestor(hasTestTag(AudioPreviewTags.CARD_B))).assertExists()
        onNodeWithTag(AudioPreviewTags.STOP_RECORDING).assertDoesNotExist()
    }

    fun noticeIsShown() = runSharedComposeUiTest {
        show(buildReadyState().copy(notice = RECORDING_INTERRUPTED_NOTICE))

        onNodeWithText(RECORDING_INTERRUPTED_NOTICE).performScrollTo().assertExists()
    }

    fun recordingStatusIsNotAnnouncedEverySecond() = runSharedComposeUiTest {
        // The elapsed time changes every second; announcing it would put TalkBack's voice into the take.
        val state = show(buildReadyState().copy(phase = PreviewPhase.Recording(TrackSlot.A, 12_400)))
        onNodeWithText("음성 A를 녹음하는 중입니다 · 0:12")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion))

        state.value = buildReadyState().copy(phase = PreviewPhase.SavingRecording(TrackSlot.A))

        onNodeWithText("녹음을 저장하는 중입니다…").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
    }

    fun noticeIsAnnounced() = runSharedComposeUiTest {
        show(buildReadyState().copy(notice = RECORDING_INTERRUPTED_NOTICE))

        onNode(hasText(RECORDING_INTERRUPTED_NOTICE) and SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
            .assertExists()
    }

    fun metronomeRowShowsSettingsAndOpensTheSheet() = runSharedComposeUiTest {
        show(PreviewUiState())

        onNodeWithText("메트로놈 · 120 BPM · 4박 · 켬").assertExists()
        openMetronomeSheet()

        onNode(hasText("메트로놈 설정") and isHeading()).assertExists()
        onNodeWithText("설정은 자동으로 저장됩니다.").assertExists()
        onNodeWithText("녹음할 때 사용").assertExists()
        onNodeWithText("두드려서 BPM 정하기").assertExists()
        onNodeWithText(CLICK_HINT).assertExists()
        onNodeWithText("이 화면을 닫으면 미리보기가 멈춥니다.").assertExists()
    }

    fun metronomeSheetShowsIosClickHintWhenConfigured() = runSharedComposeUiTest {
        show(PreviewUiState(), metronomeClickHint = Res.string.click_hint_ios)

        openMetronomeSheet()

        onNodeWithText(CLICK_HINT_IOS).assertExists()
        onNodeWithText(CLICK_HINT).assertDoesNotExist()
    }

    fun metronomeRowLocksWhileBusy() = runSharedComposeUiTest {
        show(buildReadyState().copy(phase = PreviewPhase.Playing))

        onNodeWithTag(AudioPreviewTags.METRONOME).assertIsNotEnabled()
    }

    fun bpmButtonsStopAtTheRangeEnds() = runSharedComposeUiTest {
        val changes = mutableListOf<MetronomeSettings>()
        val state = show(PreviewUiState(metronome = MetronomeSettings(bpm = 240)), onMetronomeChange = { changes += it })
        openMetronomeSheet()

        onNodeWithContentDescription("BPM 높이기").assertIsNotEnabled()
        onNodeWithContentDescription("BPM 낮추기").assertIsEnabled().performClick()
        assertEquals(239, changes.last().bpm)

        state.value = state.value.copy(metronome = MetronomeSettings(bpm = 40))
        onNodeWithContentDescription("BPM 낮추기").assertIsNotEnabled()
        onNodeWithContentDescription("BPM 높이기").assertIsEnabled().performClick()
        assertEquals(41, changes.last().bpm)
    }

    fun bpmButtonsReadTheValue() = runSharedComposeUiTest {
        val state = show(PreviewUiState(metronome = MetronomeSettings(bpm = 97)))
        openMetronomeSheet()

        onNode(hasContentDescription("BPM 낮추기") and hasStateDescription("97 BPM")).assertExists()
        onNode(hasContentDescription("BPM 높이기") and hasStateDescription("97 BPM")).assertExists()
        // The large number is read through the buttons, not as a separate stop.
        onNodeWithText("97").assertDoesNotExist()

        state.value = state.value.copy(metronome = MetronomeSettings(bpm = 98))
        onNode(hasContentDescription("BPM 높이기") and hasStateDescription("98 BPM")).assertExists()
    }

    fun beatsPerBarOptionsFitALargeFontOnANarrowSheet() = runSharedComposeUiTest {
        val selected = mutableListOf<Int>()
        setContent {
            HarmonySyncerTheme {
                // 200% font on a sheet narrower than a 360 dp phone's.
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                    Box(modifier = Modifier.width(300.dp)) { BeatsPerBarChoice(beatsPerBar = 4) { selected += it } }
                }
            }
        }

        val labels = listOf("2박", "3박", "4박", "6박")
        val widths = labels.map { label ->
            // Each option must stay on a single unclipped line; proportional system digits (e.g. iOS SF) can vary by a few px.
            onNodeWithText(label, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                    val layouts = mutableListOf<TextLayoutResult>()
                    assertTrue(getLayout(layouts))
                    val layout = layouts.single()
                    assertEquals(1, layout.lineCount, "$label wrapped to ${layout.lineCount} lines")
                    assertFalse(layout.didOverflowHeight, "$label overflowed vertically")
                    val left = layout.getLineLeft(0)
                    val right = layout.getLineRight(0)
                    assertTrue(
                        left >= -1f && right <= layout.size.width + 1f,
                        "$label spans $left..$right px in ${layout.size.width} px",
                    )
                }
            onNodeWithText(label).fetchSemanticsNode().size.width
        }
        assertTrue(widths.max() - widths.min() <= widths.max() / 10, "option widths $widths")
        onNodeWithText("6박").performClick()
        assertEquals(listOf(6), selected)
    }

    fun previewButtonStartsAndStopsTheMetronome() = runSharedComposeUiTest {
        var starts = 0
        var stops = 0
        val state = show(
            PreviewUiState(metronome = MetronomeSettings(beatsPerBar = 6, clickOn = false)),
            onStartMetronome = { starts++ },
            onStopMetronome = { stops++ },
        )
        openMetronomeSheet()

        onNodeWithText("박자 미리보기").performScrollTo().performClick()
        assertEquals(1, starts)
        state.value = state.value.copy(phase = PreviewPhase.Metronome(testMonotonicTimeNanos()))

        onNodeWithTag(AudioPreviewTags.METRONOME_BEATS).assertExists()
        onNodeWithText("미리보기 정지").performClick()
        assertEquals(1, stops)
    }

    fun previewButtonSitsBesideTheBeatIndicatorsWhenThereIsRoom() = runSharedComposeUiTest {
        setContent {
            HarmonySyncerTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1f)) {
                    Box(modifier = Modifier.requiredWidth(336.dp)) {
                        MetronomePreviewControls(
                            settings = MetronomeSettings(beatsPerBar = 6),
                            running = null,
                            onStart = {},
                            onStop = {},
                        )
                    }
                }
            }
        }

        val beats = onNodeWithTag(AudioPreviewTags.METRONOME_BEATS).getUnclippedBoundsInRoot()
        val button = onNodeWithText("박자 미리보기").getUnclippedBoundsInRoot()
        assertTrue(
            (button.left >= beats.right || button.right <= beats.left) &&
                button.top < beats.bottom && button.bottom > beats.top,
            "Preview button $button should sit beside the beat indicators $beats",
        )
    }

    fun previewButtonWrapsAndBothLabelsFitAtLargeFontOnANarrowSheet() = runSharedComposeUiTest {
        var running by mutableStateOf<PreviewPhase.Metronome?>(null)
        setContent {
            HarmonySyncerTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                    Box(modifier = Modifier.width(252.dp)) {
                        MetronomePreviewControls(
                            settings = MetronomeSettings(beatsPerBar = 6),
                            running = running,
                            onStart = { running = PreviewPhase.Metronome(startNanos = null) },
                            onStop = { running = null },
                        )
                    }
                }
            }
        }

        for (label in listOf("박자 미리보기", "미리보기 정지")) {
            val beats = onNodeWithTag(AudioPreviewTags.METRONOME_BEATS).getUnclippedBoundsInRoot()
            val button = onNodeWithText(label).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            val buttonBounds = button.getUnclippedBoundsInRoot()
            assertTrue(
                buttonBounds.top >= beats.bottom,
                "$label button $buttonBounds should wrap below the beat indicators $beats",
            )

            onNodeWithText(label, useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
                    val layouts = mutableListOf<TextLayoutResult>()
                    assertTrue(getLayout(layouts))
                    val layout = layouts.single()
                    assertFalse(layout.didOverflowHeight, "$label is clipped vertically")
                    // Compose can rebuild the paragraph at the maximum width, wider than the measured Text.
                    for (line in 0 until layout.lineCount) {
                        val left = layout.getLineLeft(line)
                        val right = layout.getLineRight(line)
                        assertTrue(
                            left >= -1f && right <= layout.size.width + 1f,
                            "$label line $line spans $left..$right px in ${layout.size.width} px",
                        )
                    }
                }
            button.performTouchInput { click() }
        }
        onNodeWithText("박자 미리보기").assertIsDisplayed()
    }

    fun dismissingTheSheetStopsTheMetronome() = runSharedComposeUiTest {
        var stops = 0
        val state = show(PreviewUiState(), onStopMetronome = { stops++ })
        openMetronomeSheet()
        state.value = state.value.copy(phase = PreviewPhase.Metronome(testMonotonicTimeNanos()))
        waitForIdle()

        dismissModalSheet()
        waitForIdle()

        assertEquals(1, stops)
        onNodeWithText("녹음할 때 사용").assertDoesNotExist()
    }

    fun recordingCardShowsPreparingThenCountIn() = runSharedComposeUiTest {
        val settings = MetronomeSettings(useForRecording = true, bpm = 40, beatsPerBar = 4, clickOn = true)
        val state = show(PreviewUiState(phase = PreviewPhase.Recording(TrackSlot.A, 0, settings, null)))

        onNodeWithText("준비 중").assertExists()
        // At 40 BPM a beat lasts 1.5 s, so 2 s after the first beat is beat 1 with a wide margin either side.
        state.value = state.value.copy(
            phase = PreviewPhase.Recording(TrackSlot.A, 0, settings, testMonotonicTimeNanos() - 2_000_000_000),
        )

        onNodeWithText("카운트인 2/4").assertExists()
        onNodeWithTag(AudioPreviewTags.METRONOME_BEATS).assertExists()
    }

    fun recordingWithoutMetronomeHasNoBeats() = runSharedComposeUiTest {
        show(PreviewUiState(phase = PreviewPhase.Recording(TrackSlot.A, 0)))

        onNodeWithTag(AudioPreviewTags.METRONOME_BEATS).assertDoesNotExist()
        onNodeWithText("준비 중").assertDoesNotExist()
    }

    fun exportButtonReplacesTheSampleLinkOnceBothFilesAreChosen() = runSharedComposeUiTest {
        var exports = 0
        val state = show(buildReadyState().copy(trackB = null), onExport = { exports++ })
        onNodeWithTag(AudioPreviewTags.EXPORT).assertDoesNotExist()
        onNodeWithTag(AudioPreviewTags.SAMPLE).assertExists()

        state.value = buildReadyState()

        onNodeWithTag(AudioPreviewTags.SAMPLE).assertDoesNotExist()
        onNodeWithTag(AudioPreviewTags.EXPORT).performScrollTo().assertIsEnabled()
            .assertTextContains("합본 저장").performClick()
        assertEquals(1, exports)
    }

    fun exportingShowsItsStatusAndLocksControls() = runSharedComposeUiTest {
        show(buildReadyState().copy(phase = PreviewPhase.Exporting))

        onNodeWithText("합본을 저장하는 중입니다…").assertExists()
        onNodeWithText(EXPORT_LOCK_NOTICE).assertExists()
        onNodeWithText(LOCK_NOTICE).assertDoesNotExist()
        for (tag in listOf(
            AudioPreviewTags.EXPORT,
            AudioPreviewTags.PLAY,
            AudioPreviewTags.VOLUME_B,
            AudioPreviewTags.TIMING,
            AudioPreviewTags.SELECT_B,
        )) {
            onNodeWithTag(tag).assertIsNotEnabled()
        }
    }

    fun darkThemeRendersReadyControls() = runSharedComposeUiTest {
        show(buildReadyState(), darkTheme = true, canRecord = true)

        onNodeWithText("함께 들을 준비가 됐습니다").assertIsDisplayed()
        onNodeWithTag(AudioPreviewTags.PLAY).performScrollTo().assertIsEnabled()
        onNodeWithTag(AudioPreviewTags.EXPORT).performScrollTo().assertIsEnabled()
        onNodeWithTag(AudioPreviewTags.METRONOME).performScrollTo().assertIsEnabled()
    }

    private fun ComposeUiTest.openMetronomeSheet() {
        onNodeWithTag(AudioPreviewTags.METRONOME).performScrollTo().performClick()
        waitForIdle()
    }

    /** `setContent` may run once per test, so tests change the returned state instead. */
    private fun ComposeUiTest.show(
        initial: PreviewUiState,
        onSettingsChange: (MixSettings) -> Unit = {},
        onLoadSample: () -> Unit = {},
        canRecord: Boolean = false,
        onRecord: (TrackSlot) -> Unit = {},
        onStopRecording: () -> Unit = {},
        onMetronomeChange: (MetronomeSettings) -> Unit = {},
        onStartMetronome: () -> Unit = {},
        onStopMetronome: () -> Unit = {},
        metronomeClickHint: StringResource = Res.string.click_hint,
        onExport: () -> Unit = {},
        darkTheme: Boolean = false,
    ): MutableState<PreviewUiState> {
        val state = mutableStateOf(initial)
        setContent {
            HarmonySyncerTheme(darkTheme = darkTheme) {
                AudioPreviewScreen(
                    state.value,
                    onSelectA = {}, onSelectB = {}, onSettingsChange = onSettingsChange, onPlay = {}, onStop = {},
                    onLoadSample = onLoadSample,
                    canRecord = canRecord,
                    onRecord = onRecord,
                    onStopRecording = onStopRecording,
                    onMetronomeChange = onMetronomeChange,
                    onStartMetronome = onStartMetronome,
                    onStopMetronome = onStopMetronome,
                    metronomeClickHint = metronomeClickHint,
                    onExport = onExport,
                )
            }
        }
        return state
    }

    private fun buildReadyState() = PreviewUiState(
        trackA = ClipInfo("A.wav", 48_000, 48_000),
        trackB = ClipInfo("B.wav", 48_000, 48_000),
    )

    private fun hasClickLabel(label: String) = SemanticsMatcher("onClick label is $label") {
        it.config.getOrElseNullable(SemanticsActions.OnClick) { null }?.label == label
    }

    private const val LOCK_NOTICE = "재생 중에는 바꿀 수 없습니다. 정지하면 다시 조절할 수 있습니다."
    private const val RECORDING_LOCK_NOTICE = "녹음 중에는 바꿀 수 없습니다. 녹음을 멈추면 다시 조절할 수 있습니다."
    private const val EXPORT_LOCK_NOTICE = "저장하는 동안에는 바꿀 수 없습니다. 저장이 끝나면 다시 조절할 수 있습니다."
    private const val KEPT_NOTICE = "기존 파일과 설정은 그대로입니다."
    private const val CLICK_HINT = "녹음 중에는 이어폰으로 나갈 때만 납니다. 블루투스 스피커로는 녹음에 섞일 수 있습니다"
    private const val CLICK_HINT_IOS =
        "녹음 중 아이폰 스피커의 클릭음은 꺼집니다. 일부 블루투스 연결에서는 미리보기의 클릭음이 들려도 녹음 중에는 카운트인과 박자가 화면에만 표시됩니다."
}
