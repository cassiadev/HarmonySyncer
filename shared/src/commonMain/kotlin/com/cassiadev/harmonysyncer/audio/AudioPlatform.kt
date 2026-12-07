package com.cassiadev.harmonysyncer.audio

internal expect fun monotonicTimeNanos(): Long

internal expect fun Throwable.isAudioOutOfMemory(): Boolean
