package com.cassiadev.harmonysyncer.audio

import kotlinx.cinterop.ExperimentalForeignApi
import platform.posix.CLOCK_UPTIME_RAW
import platform.posix.clock_gettime_nsec_np

@OptIn(ExperimentalForeignApi::class)
internal actual fun monotonicTimeNanos(): Long =
    clock_gettime_nsec_np(CLOCK_UPTIME_RAW.toUInt()).toLong()

internal actual fun Throwable.isAudioOutOfMemory(): Boolean = false
