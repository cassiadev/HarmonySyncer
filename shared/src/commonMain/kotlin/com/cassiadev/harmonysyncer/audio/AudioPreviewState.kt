package com.cassiadev.harmonysyncer.audio

enum class TrackSlot { A, B }

data class LoadedAudioFile(val name: String, val clip: PcmClip)

/** [isSample] marks the bundled harmony sample, whose recordings need a CC BY credit on screen. */
data class ClipInfo(val name: String, val sampleRate: Int, val frameCount: Int, val isSample: Boolean = false) {
    val durationSeconds: Float get() = frameCount / sampleRate.toFloat()
}

/** What the preview is busy with; only one load or one preview runs at a time. */
sealed interface PreviewPhase {
    data object Idle : PreviewPhase
    data class Loading(val slot: TrackSlot) : PreviewPhase
    /** Loading the bundled harmony sample into both slots. */
    data object LoadingSample : PreviewPhase
    data object Rendering : PreviewPhase
    data object Playing : PreviewPhase
    /**
     * Recording into [slot]; [elapsedMs] counts the audio kept so far. A metronome take carries its frozen
     * [metronome] settings and, once decided, the monotonic time of its first count-in beat.
     */
    data class Recording(
        val slot: TrackSlot,
        val elapsedMs: Long,
        val metronome: MetronomeSettings? = null,
        val countInStartNanos: Long? = null,
    ) : PreviewPhase
    /** Saving the finished take of [slot] to shared storage. */
    data class SavingRecording(val slot: TrackSlot) : PreviewPhase
    /** Mixing both slots and saving the result to shared storage. */
    data object Exporting : PreviewPhase
    /** The metronome running on its own; [startNanos] is its first beat, null until the click track has one. */
    data class Metronome(val startNanos: Long?) : PreviewPhase
}

data class PreviewUiState(
    val trackA: ClipInfo? = null,
    val trackB: ClipInfo? = null,
    val phase: PreviewPhase = PreviewPhase.Idle,
    val settings: MixSettings = MixSettings(),
    val error: String? = null,
    /** Set only while [error] reports a failed file load into this slot. */
    val failedSlot: TrackSlot? = null,
    /** Information that is not an error, such as a take saved after an interruption. */
    val notice: String? = null,
    val metronome: MetronomeSettings = MetronomeSettings(),
) {
    val isLoading: Boolean get() = phase is PreviewPhase.Loading || phase == PreviewPhase.LoadingSample
    val isPlaying: Boolean get() = phase == PreviewPhase.Rendering || phase == PreviewPhase.Playing
    val isRecording: Boolean get() = phase is PreviewPhase.Recording || phase is PreviewPhase.SavingRecording
    val isExporting: Boolean get() = phase == PreviewPhase.Exporting
    val canEdit: Boolean get() = phase == PreviewPhase.Idle
    val canPlay: Boolean
        get() = canEdit && trackA != null && trackB != null
}
