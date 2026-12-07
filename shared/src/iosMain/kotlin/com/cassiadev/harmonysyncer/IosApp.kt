@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.cassiadev.harmonysyncer

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.uikit.LocalUIViewController
import androidx.compose.ui.window.ComposeUIViewController
import com.cassiadev.harmonysyncer.audio.AudioPreviewSession
import com.cassiadev.harmonysyncer.audio.IosAudio
import com.cassiadev.harmonysyncer.audio.IosAudioRepository
import com.cassiadev.harmonysyncer.audio.METRONOME_BEATS_PER_BAR
import com.cassiadev.harmonysyncer.audio.METRONOME_MAX_BPM
import com.cassiadev.harmonysyncer.audio.METRONOME_MIN_BPM
import com.cassiadev.harmonysyncer.audio.MetronomeSettings
import com.cassiadev.harmonysyncer.audio.TrackSlot
import com.cassiadev.harmonysyncer.audio.normalizePreviewRates
import com.cassiadev.harmonysyncer.audio.preparePreview
import com.cassiadev.harmonysyncer.resources.Res
import com.cassiadev.harmonysyncer.resources.click_hint_ios
import com.cassiadev.harmonysyncer.ui.AudioPreviewScreen
import com.cassiadev.harmonysyncer.ui.theme.HarmonySyncerTheme
import kotlin.experimental.ExperimentalObjCRefinement
import kotlin.native.HiddenFromObjC
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.AVFAudio.AVAudioSession
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.UIKit.UIBackgroundTaskInvalid
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeAudio
import platform.darwin.NSObject

fun makeHarmonySyncerViewController(): UIViewController = ComposeUIViewController {
    val scope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    val session = remember { createIosSession(scope) }
    val picker = remember { AudioDocumentPicker() }
    val host = LocalUIViewController.current

    LaunchedEffect(session) {
        snapshotFlow { session.state.isRecording || session.state.isExporting }.collectLatest { finishingAudio ->
            if (finishingAudio) withBackgroundTime { awaitCancellation() }
        }
    }

    DisposableEffect(session) {
        val notifications = NSNotificationCenter.defaultCenter
        val background = notifications.addObserverForName(
            UIApplicationDidEnterBackgroundNotification,
            null,
            NSOperationQueue.mainQueue,
        ) {
            session.interruptRecording()
            session.stop()
        }
        val foreground = notifications.addObserverForName(
            UIApplicationWillEnterForegroundNotification,
            null,
            NSOperationQueue.mainQueue,
        ) { session.recoverDrafts() }
        session.recoverDrafts()
        onDispose {
            notifications.removeObserver(background)
            notifications.removeObserver(foreground)
            session.close()
        }
    }

    fun select(slot: TrackSlot) {
        picker.open(host) { session.selectFile(slot, it) }
    }

    HarmonySyncerTheme {
        Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
            AudioPreviewScreen(
                state = session.state,
                onSelectA = { select(TrackSlot.A) },
                onSelectB = { select(TrackSlot.B) },
                onSettingsChange = session::updateSettings,
                onPlay = session::play,
                onStop = session::stop,
                onLoadSample = session::loadSample,
                modifier = Modifier.padding(innerPadding),
                canRecord = true,
                onRecord = { slot ->
                    AVAudioSession.sharedInstance().requestRecordPermission { granted ->
                        scope.launch {
                            if (granted) session.startRecording(slot) else session.reportMicrophoneDenied()
                        }
                    }
                },
                onStopRecording = session::stopRecording,
                onMetronomeChange = session::updateMetronome,
                onStartMetronome = session::startMetronome,
                onStopMetronome = session::stopMetronome,
                metronomeClickHint = Res.string.click_hint_ios,
                onExport = session::exportMix,
            )
        }
    }
}

private fun createIosSession(scope: CoroutineScope): AudioPreviewSession<NSURL> {
    val metronome = IosMetronomeSettings()
    val audio = IosAudio(metronome::load)
    val audioRepository = IosAudioRepository()
    val timestamp = NSDateFormatter().apply {
        locale = NSLocale(localeIdentifier = "en_US_POSIX")
        dateFormat = "yyyyMMdd-HHmmss"
    }
    return AudioPreviewSession(
        scope = scope,
        ioDispatcher = Dispatchers.IO,
        renderDispatcher = Dispatchers.Default,
        loadFile = audioRepository::load,
        render = { a, b, settings ->
            val context = currentCoroutineContext()
            preparePreview(a, b, settings, checkActive = { context.ensureActive() })
        },
        playPreview = audio::play,
        stopPlayback = audio::stopPlayback,
        closePlayback = audio::close,
        loadSamplePair = audioRepository::loadSamplePair,
        normalize = { a, b ->
            val context = currentCoroutineContext()
            normalizePreviewRates(a, b, checkActive = { context.ensureActive() })
        },
        recordTake = { name, stop, progress, anchor ->
            audio.record({ rate -> audioRepository.openDraft(name, rate) }, stop, progress, anchor)
        },
        saveRecording = audioRepository::save,
        recoverRecordings = audioRepository::recover,
        fileTimestamp = { timestamp.stringFromDate(NSDate()) },
        loadMetronome = metronome::load,
        saveMetronome = metronome::save,
        playClicks = audio::playClicks,
        restartClicks = audio::restartClicks,
    )
}

private class AudioDocumentPicker : NSObject(), UIDocumentPickerDelegateProtocol {
    private var onPick: ((NSURL) -> Unit)? = null

    fun open(host: UIViewController, onPick: (NSURL) -> Unit) {
        if (host.presentedViewController != null) return
        this.onPick = onPick
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeAudio), asCopy = false)
        picker.delegate = this
        picker.allowsMultipleSelection = false
        host.presentViewController(picker, animated = true, completion = null)
    }

    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        val callback = onPick
        onPick = null
        (didPickDocumentsAtURLs.firstOrNull() as? NSURL)?.let { callback?.invoke(it) }
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        onPick = null
    }
}

@OptIn(ExperimentalObjCRefinement::class)
@HiddenFromObjC
class IosMetronomeSettings(
    private val defaults: NSUserDefaults = NSUserDefaults.standardUserDefaults,
) {

    fun load(): MetronomeSettings {
        val settings = MetronomeSettings()
        return MetronomeSettings(
            useForRecording = value("useForRecording")?.boolValue ?: settings.useForRecording,
            bpm = value("bpm")?.intValue?.takeIf { it in METRONOME_MIN_BPM..METRONOME_MAX_BPM } ?: settings.bpm,
            beatsPerBar = value("beatsPerBar")?.intValue?.takeIf { it in METRONOME_BEATS_PER_BAR } ?: settings.beatsPerBar,
            clickOn = value("clickOn")?.boolValue ?: settings.clickOn,
        )
    }

    fun save(settings: MetronomeSettings) {
        defaults.setBool(settings.useForRecording, forKey = "metronome.useForRecording")
        defaults.setInteger(settings.bpm.toLong(), forKey = "metronome.bpm")
        defaults.setInteger(settings.beatsPerBar.toLong(), forKey = "metronome.beatsPerBar")
        defaults.setBool(settings.clickOn, forKey = "metronome.clickOn")
    }

    private fun value(key: String): NSNumber? = defaults.objectForKey("metronome.$key") as? NSNumber
}

/** Keeps an in-progress take or mix eligible to finish when the app goes to the background. */
private suspend fun withBackgroundTime(work: suspend () -> Unit) {
    val app = UIApplication.sharedApplication
    var task = UIBackgroundTaskInvalid
    withContext(Dispatchers.Main.immediate) {
        fun endTask() {
            if (task != UIBackgroundTaskInvalid) app.endBackgroundTask(task)
            task = UIBackgroundTaskInvalid
        }
        task = app.beginBackgroundTaskWithName("Finish audio", expirationHandler = ::endTask)
        try {
            work()
        } finally {
            endTask()
        }
    }
}
