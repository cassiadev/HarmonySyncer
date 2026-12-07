package com.cassiadev.harmonysyncer.audio

import java.io.InputStream

/** Reads a bounded WAV without closing [input]. */
fun readWavPcm16(input: InputStream): PcmClip =
    readWavPcm16(read = input::read, readByte = input::read)
