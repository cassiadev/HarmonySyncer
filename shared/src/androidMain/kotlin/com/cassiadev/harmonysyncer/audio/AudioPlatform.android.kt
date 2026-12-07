package com.cassiadev.harmonysyncer.audio

internal actual fun monotonicTimeNanos(): Long = System.nanoTime()

internal actual fun Throwable.isAudioOutOfMemory(): Boolean = this is OutOfMemoryError
