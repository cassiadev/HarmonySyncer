@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.cassiadev.harmonysyncer.audio

import kotlin.experimental.ExperimentalObjCRefinement
import kotlin.native.HiddenFromObjC
import kotlinx.cinterop.LongVar
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import platform.AudioToolbox.ExtAudioFileDispose
import platform.AudioToolbox.ExtAudioFileGetProperty
import platform.AudioToolbox.ExtAudioFileOpenURL
import platform.AudioToolbox.ExtAudioFileRead
import platform.AudioToolbox.ExtAudioFileRefVar
import platform.AudioToolbox.ExtAudioFileSetProperty
import platform.AudioToolbox.kExtAudioFileProperty_ClientDataFormat
import platform.AudioToolbox.kExtAudioFileProperty_FileDataFormat
import platform.AudioToolbox.kExtAudioFileProperty_FileLengthFrames
import platform.CoreAudioTypes.AudioBufferList
import platform.CoreAudioTypes.AudioStreamBasicDescription
import platform.CoreAudioTypes.kAudioFormatFlagIsPacked
import platform.CoreAudioTypes.kAudioFormatFlagIsSignedInteger
import platform.CoreAudioTypes.kAudioFormatLinearPCM
import platform.CoreAudioTypes.kAudioFormatMPEG4AAC
import platform.CoreAudioTypes.kAudioFormatMPEG4AAC_ELD
import platform.CoreAudioTypes.kAudioFormatMPEG4AAC_ELD_SBR
import platform.CoreAudioTypes.kAudioFormatMPEG4AAC_ELD_V2
import platform.CoreAudioTypes.kAudioFormatMPEG4AAC_HE
import platform.CoreAudioTypes.kAudioFormatMPEG4AAC_HE_V2
import platform.CoreAudioTypes.kAudioFormatMPEG4AAC_LD
import platform.CoreAudioTypes.kAudioFormatMPEG4AAC_Spatial
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSBundle
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileCoordinator
import platform.Foundation.NSFileManager
import platform.Foundation.NSLock
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask
import platform.posix.EEXIST
import platform.posix.EINTR
import platform.posix.O_CREAT
import platform.posix.O_EXCL
import platform.posix.O_RDONLY
import platform.posix.O_WRONLY
import platform.posix.RENAME_EXCL
import platform.posix.S_IFMT
import platform.posix.S_IFREG
import platform.posix.S_IRUSR
import platform.posix.S_IWUSR
import platform.posix.close as closeFile
import platform.posix.errno
import platform.posix.fstat
import platform.posix.fsync
import platform.posix.mkstemp
import platform.posix.open
import platform.posix.read
import platform.posix.renamex_np
import platform.posix.stat
import platform.posix.unlink
import platform.posix.write

private const val MAX_NAME_SUFFIX = 99
private const val FILE_CHUNK_BYTES = 65_536
private const val DECODE_CHUNK_FRAMES = 8_192
private const val DEMO_RATE = 48_000
private const val DEMO_FRAMES = DEMO_RATE * 8
private val DRAFT_NAME = Regex("""(.+)@(\d+)\.pcm""")
private val AAC_FORMATS = setOf(
    kAudioFormatMPEG4AAC, kAudioFormatMPEG4AAC_HE, kAudioFormatMPEG4AAC_HE_V2,
    kAudioFormatMPEG4AAC_LD, kAudioFormatMPEG4AAC_ELD, kAudioFormatMPEG4AAC_ELD_SBR,
    kAudioFormatMPEG4AAC_ELD_V2, kAudioFormatMPEG4AAC_Spatial,
)

/** Call on the controller's I/O dispatcher. User audio is read and saved locally. */
@OptIn(ExperimentalObjCRefinement::class)
@HiddenFromObjC
class IosAudioRepository(
    private val documentsDirectory: String? = null,
    private val draftsDirectory: String? = null,
) {
    private val files = NSFileManager.defaultManager

    suspend fun load(url: NSURL): LoadedAudioFile {
        val context = currentCoroutineContext()
        val name = url.lastPathComponent?.takeIf(String::isNotBlank) ?: "선택한 오디오"
        val scoped = url.startAccessingSecurityScopedResource()
        return try {
            // The coordinator may provide a different file URL when the document comes from a file provider.
            var result: Result<PcmClip>? = null
            NSFileCoordinator().coordinateReadingItemAtURL(url, options = 0u, error = null) { coordinatedUrl ->
                result = runCatching {
                    val selected = requireNotNull(coordinatedUrl) { "선택한 파일을 열 수 없습니다." }
                    readAudio(selected) { context.ensureActive() }
                }
            }
            val clip = result?.getOrThrow()
                ?: throw IllegalArgumentException("파일에 접근할 수 없습니다. 파일을 다시 선택해 주세요.")
            context.ensureActive()
            LoadedAudioFile(name, clip)
        } finally {
            if (scoped) url.stopAccessingSecurityScopedResource()
        }
    }

    suspend fun save(displayName: String, wav: ByteArray) {
        val context = currentCoroutineContext()
        publish(displayName, wav, alreadyPublishedIsSuccess = false) { context.ensureActive() }
    }

    fun openDraft(baseName: String, sampleRate: Int): TakeDraft? {
        require(sampleRate in 1..PCM_MAX_SAMPLE_RATE)
        val directory = draftDirectory(create = true) ?: return null
        val documents = documentsPath(create = false)
        for (attempt in 1..MAX_NAME_SUFFIX) {
            val stem = if (attempt == 1) baseName else "$baseName-$attempt"
            val displayName = "$stem.wav"
            if (documents != null && files.fileExistsAtPath("$documents/$displayName")) continue
            val path = "$directory/$stem@$sampleRate.pcm"
            if (!DraftClaims.claim(path)) continue
            val descriptor = open(path, O_WRONLY or O_CREAT or O_EXCL, S_IRUSR or S_IWUSR)
            if (descriptor >= 0) return IosDraft(path, displayName, descriptor)
            val error = errno
            DraftClaims.release(path)
            if (error != EEXIST) return null
        }
        return null
    }

    suspend fun recover(): Int {
        val directory = draftDirectory(create = false) ?: return 0
        val context = currentCoroutineContext()
        val checkActive = { context.ensureActive() }
        val entries = files.contentsOfDirectoryAtPath(directory, error = null)
            .orEmpty().filterIsInstance<String>().sorted()
        var recovered = 0
        for (entry in entries) {
            checkActive()
            val match = DRAFT_NAME.matchEntire(entry) ?: continue
            val rate = match.groupValues[2].toIntOrNull()?.takeIf { it in 1..PCM_MAX_SAMPLE_RATE } ?: continue
            val path = "$directory/$entry"
            if (!DraftClaims.claim(path)) continue
            try {
                val bytes = readFile(path, rate * AUDIO_MAX_DURATION_SECONDS * Short.SIZE_BYTES, checkActive)
                if (bytes.size >= Short.SIZE_BYTES) {
                    val clip = PcmClip(decodePcm16(bytes), rate)
                    val name = "${match.groupValues[1]}.wav"
                    publish(name, encodeWavPcm16(clip), alreadyPublishedIsSuccess = true, checkActive)
                    recovered++
                }
                unlink(path)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Keep the draft intact for a later retry.
            } finally {
                DraftClaims.release(path)
            }
        }
        return recovered
    }

    suspend fun loadSamplePair(): Pair<LoadedAudioFile, LoadedAudioFile> {
        val context = currentCoroutineContext()
        fun loadSample(asset: String, name: String): LoadedAudioFile {
            val path = checkNotNull(NSBundle.mainBundle.pathForResource(asset, ofType = "pcm", inDirectory = "vocals")) {
                "앱에 포함된 샘플을 찾을 수 없습니다."
            }
            val bytes = readFile(path, DEMO_FRAMES * Short.SIZE_BYTES) { context.ensureActive() }
            check(bytes.size == DEMO_FRAMES * Short.SIZE_BYTES) { "앱에 포함된 샘플을 읽을 수 없습니다." }
            return LoadedAudioFile(name, PcmClip(decodePcm16(bytes), DEMO_RATE))
        }
        return loadSample("locus_iste_soprano", "Locus iste · 소프라노") to
            loadSample("locus_iste_alto", "Locus iste · 알토")
    }

    private fun directoryPath(directory: ULong, create: Boolean): String? =
        files.URLForDirectory(directory, NSUserDomainMask, appropriateForURL = null, create = create, error = null)?.path

    private fun documentsPath(create: Boolean): String? {
        val override = documentsDirectory ?: return directoryPath(NSDocumentDirectory, create)
        if (create && !files.fileExistsAtPath(override)) {
            if (!files.createDirectoryAtPath(override, withIntermediateDirectories = true, attributes = null, error = null)) {
                return null
            }
        }
        return override
    }

    private fun draftDirectory(create: Boolean): String? {
        val path = draftsDirectory ?: run {
            val support = directoryPath(NSApplicationSupportDirectory, create) ?: return null
            "$support/recording-drafts"
        }
        if (create && !files.fileExistsAtPath(path)) {
            if (!files.createDirectoryAtPath(path, withIntermediateDirectories = true, attributes = null, error = null)) {
                return null
            }
            if (draftsDirectory == null) {
                NSURL.fileURLWithPath(path, isDirectory = true)
                    .setResourceValue(true, NSURLIsExcludedFromBackupKey, error = null)
            }
        }
        return path
    }

    private fun publish(
        displayName: String,
        wav: ByteArray,
        alreadyPublishedIsSuccess: Boolean,
        checkActive: () -> Unit,
    ) {
        check('/' !in displayName && displayName.endsWith(".wav")) { "저장할 파일 이름이 올바르지 않습니다." }
        val documents = checkNotNull(documentsPath(create = true)) {
            "오디오를 저장할 폴더를 열 수 없습니다."
        }
        val template = "${NSTemporaryDirectory().trimEnd('/')}/harmony-export-XXXXXX".encodeToByteArray() + 0.toByte()
        val descriptor = template.usePinned { mkstemp(it.addressOf(0)) }
        check(descriptor >= 0) { "오디오를 저장할 파일을 만들 수 없습니다." }
        val stagingPath = template.decodeToString(endIndex = template.size - 1)
        try {
            val written = try {
                writeAll(descriptor, wav, checkActive) && fsync(descriptor) == 0
            } finally {
                closeFile(descriptor)
            }
            check(written) { "오디오를 파일에 모두 저장할 수 없습니다." }
            val baseName = displayName.removeSuffix(".wav")
            for (attempt in 1..MAX_NAME_SUFFIX) {
                checkActive()
                val name = if (attempt == 1) displayName else "$baseName-$attempt.wav"
                val destination = "$documents/$name"
                // If the app exited between publication and draft deletion, retain the published copy.
                if (alreadyPublishedIsSuccess && files.contentsEqualAtPath(stagingPath, destination)) return
                if (renamex_np(stagingPath, destination, RENAME_EXCL.toUInt()) == 0) return
                check(errno == EEXIST) { "오디오를 파일 앱에 저장할 수 없습니다." }
            }
            error("같은 이름의 파일이 너무 많아 저장할 수 없습니다.")
        } finally {
            unlink(stagingPath)
        }
    }
}

private class IosDraft(
    private val path: String,
    override val displayName: String,
    private var descriptor: Int,
) : TakeDraft {
    override var isIntact = true
        private set

    override fun append(samples: ShortArray, offset: Int, count: Int): Boolean {
        if (!isIntact || descriptor < 0) {
            isIntact = false
            return false
        }
        val bytes = ByteArray(count * Short.SIZE_BYTES)
        repeat(count) { index ->
            val sample = samples[offset + index].toInt()
            bytes[index * Short.SIZE_BYTES] = sample.toByte()
            bytes[index * Short.SIZE_BYTES + 1] = (sample shr 8).toByte()
        }
        isIntact = writeAll(descriptor, bytes) { }
        return isIntact
    }

    override fun close() {
        if (descriptor >= 0) closeFile(descriptor)
        descriptor = -1
    }

    override fun delete() {
        close()
        unlink(path)
    }

    override fun release() {
        close()
        DraftClaims.release(path)
    }
}

private object DraftClaims {
    private val lock = NSLock()
    private val paths = mutableSetOf<String>()

    fun claim(path: String): Boolean {
        lock.lock()
        return try {
            paths.add(path)
        } finally {
            lock.unlock()
        }
    }

    fun release(path: String) {
        lock.lock()
        try {
            paths.remove(path)
        } finally {
            lock.unlock()
        }
    }
}

private fun readAudio(url: NSURL, checkActive: () -> Unit): PcmClip {
    val path = requireNotNull(url.path) { "선택한 파일을 열 수 없습니다." }
    val wav = memScoped {
        val descriptor = open(path, O_RDONLY)
        require(descriptor >= 0) { "선택한 파일을 열 수 없습니다." }
        try {
            val metadata = alloc<stat>()
            require(fstat(descriptor, metadata.ptr) == 0 && (metadata.st_mode.toInt() and S_IFMT) == S_IFREG) {
                "파일을 읽을 수 없습니다. 파일을 다시 선택해 주세요."
            }
            val size = metadata.st_size
            require(size in 0..AUDIO_MAX_FILE_BYTES.toLong()) { AUDIO_TOO_LARGE_MESSAGE }
            val reader = BoundedFileReader(descriptor, checkActive)
            val header = ByteArray(12)
            val headerCount = reader.readUpTo(header, minOf(header.size, size.toInt()))
            reader.rewindPrefix(header, headerCount)
            when {
                headerCount >= 4 && header.decodeToString(0, 4) == "RIFF" ->
                    readWavPcm16(reader::readChunk, reader::readByte, checkActive)
                headerCount == 12 && header.decodeToString(4, 8) == "ftyp" -> {
                    validateMpeg4Boxes(reader, size.toInt(), checkActive)
                    null
                }
                else -> throw IllegalArgumentException("WAV 또는 AAC 방식의 M4A 파일을 선택해 주세요.")
            }
        } finally {
            closeFile(descriptor)
        }
    }
    return wav ?: readM4a(url, checkActive)
}

private fun readM4a(url: NSURL, checkActive: () -> Unit): PcmClip = memScoped {
    val handle = alloc<ExtAudioFileRefVar>()
    handle.value = null
    val cfUrl = requireNotNull(CFBridgingRetain(url)) { "선택한 파일을 열 수 없습니다." }
    val opened = try {
        ExtAudioFileOpenURL(cfUrl.reinterpret(), handle.ptr)
    } finally {
        CFBridgingRelease(cfUrl)
    }
    val file = requireNotNull(handle.value.takeIf { opened == 0 }) { "M4A 파일이 손상됐거나 지원하지 않는 형식입니다." }
    try {
        val format = alloc<AudioStreamBasicDescription>()
        val size = alloc<UIntVar>()
        val formatSize = sizeOf<AudioStreamBasicDescription>().toUInt()
        size.value = formatSize
        require(ExtAudioFileGetProperty(file, kExtAudioFileProperty_FileDataFormat, size.ptr, format.ptr) == 0) {
            "M4A 파일에 오디오가 없습니다."
        }
        require(format.mFormatID in AAC_FORMATS) {
            "AAC 방식의 M4A 파일을 선택해 주세요. 이 파일의 압축 방식은 지원하지 않습니다."
        }
        val rawRate = format.mSampleRate
        val rate = rawRate.toInt()
        require(rawRate.isFinite() && rawRate == rate.toDouble() && rate in 1..PCM_MAX_SAMPLE_RATE) {
            "M4A 샘플레이트는 1 Hz 이상, 192 kHz 이하여야 합니다."
        }
        val channels = format.mChannelsPerFrame.toInt()
        require(channels in 1..2) { "모노 또는 스테레오 M4A 파일을 선택해 주세요." }

        val limit = rate * AUDIO_MAX_DURATION_SECONDS
        // FileLengthFrames can differ from decoded AAC frames (priming, edit lists, HE-AAC); use it only as a hint.
        val fileLength = alloc<LongVar>()
        size.value = sizeOf<LongVar>().toUInt()
        val initialCapacity = if (ExtAudioFileGetProperty(
                file,
                kExtAudioFileProperty_FileLengthFrames,
                size.ptr,
                fileLength.ptr,
            ) == 0 && fileLength.value in 1L..limit.toLong()
        ) {
            fileLength.value.toInt()
        } else {
            minOf(limit, 16_384)
        }

        val bytesPerFrame = channels * Short.SIZE_BYTES
        format.mSampleRate = rate.toDouble()
        format.mFormatID = kAudioFormatLinearPCM
        format.mFormatFlags = kAudioFormatFlagIsSignedInteger or kAudioFormatFlagIsPacked
        format.mBytesPerPacket = bytesPerFrame.toUInt()
        format.mFramesPerPacket = 1u
        format.mBytesPerFrame = bytesPerFrame.toUInt()
        format.mBitsPerChannel = 16u
        format.mReserved = 0u
        require(ExtAudioFileSetProperty(file, kExtAudioFileProperty_ClientDataFormat, formatSize, format.ptr) == 0) {
            "이 기기의 M4A 오디오 변환 형식은 지원하지 않습니다."
        }

        var samples = ShortArray(initialCapacity)
        val chunk = ShortArray(DECODE_CHUNK_FRAMES * channels)
        val bufferList = alloc<AudioBufferList>()
        bufferList.mNumberBuffers = 1u
        val buffer = bufferList.mBuffers[0]
        buffer.mNumberChannels = channels.toUInt()
        val frameCount = alloc<UIntVar>()
        var position = 0
        chunk.usePinned { pinned ->
            buffer.mData = pinned.addressOf(0)
            while (true) {
                checkActive()
                // Request up to one frame past the limit so a file over 60 seconds is rejected instead of truncated.
                val requested = minOf((limit - position).coerceAtLeast(0) + 1, DECODE_CHUNK_FRAMES)
                frameCount.value = requested.toUInt()
                buffer.mDataByteSize = (requested * bytesPerFrame).toUInt()
                require(ExtAudioFileRead(file, frameCount.ptr, bufferList.ptr) == 0) { "M4A 오디오를 읽을 수 없습니다." }
                val frames = frameCount.value.toInt()
                if (frames == 0) break
                require(frames in 1..requested) { "M4A 오디오를 읽을 수 없습니다." }
                require(frames <= limit - position) { AUDIO_TOO_LONG_MESSAGE }
                if (position + frames > samples.size) {
                    val grown = minOf(limit.toLong(), maxOf((position + frames).toLong(), samples.size.toLong() * 2)).toInt()
                    samples = samples.copyOf(grown)
                }
                if (channels == 1) {
                    chunk.copyInto(samples, destinationOffset = position, endIndex = frames)
                } else {
                    repeat(frames) { frame ->
                        samples[position + frame] = ((chunk[frame * 2].toInt() + chunk[frame * 2 + 1].toInt()) / 2).toShort()
                    }
                }
                position += frames
            }
        }
        require(position > 0) { "M4A 파일에 오디오 데이터가 없습니다." }
        PcmClip(if (position == samples.size) samples else samples.copyOf(position), rate)
    } finally {
        ExtAudioFileDispose(file)
    }
}

private fun validateMpeg4Boxes(reader: BoundedFileReader, totalBytes: Int, checkActive: () -> Unit) {
    val header = ByteArray(8)
    val scratch = ByteArray(FILE_CHUNK_BYTES)
    fun readUnsigned(width: Int): ULong {
        var value = 0uL
        repeat(width) { index -> value = (value shl 8) or header[index].toUByte().toULong() }
        return value
    }
    var position = 0
    while (position < totalBytes) {
        checkActive()
        val remaining = totalBytes - position
        require(remaining >= 8) { "M4A 파일의 뒷부분이 잘렸습니다." }
        reader.readExact(header, 8)
        val size32 = readUnsigned(4)
        val headerSize = if (size32 == 1uL) 16 else 8
        require(remaining >= headerSize) { "M4A 파일의 뒷부분이 잘렸습니다." }
        val size = when (size32) {
            0uL -> remaining.toULong()
            1uL -> {
                reader.readExact(header, 8)
                readUnsigned(8)
            }
            else -> size32
        }
        require(size >= headerSize.toULong() && size <= remaining.toULong()) {
            "M4A 파일이 잘렸거나 파일 크기 정보가 올바르지 않습니다."
        }
        reader.discardExact(size.toInt() - headerSize, scratch)
        position += size.toInt()
    }
    require(reader.readByte() == -1) { "파일을 읽는 중에 길이가 바뀌었습니다. 파일을 다시 선택해 주세요." }
}

private class BoundedFileReader(
    private val descriptor: Int,
    private val checkActive: () -> Unit,
) {
    private var prefix = ByteArray(0)
    private var prefixOffset = 0
    private var prefixCount = 0
    private val singleByte = ByteArray(1)

    fun rewindPrefix(bytes: ByteArray, count: Int) {
        prefix = bytes
        prefixOffset = 0
        prefixCount = count
    }

    fun readChunk(target: ByteArray, start: Int, count: Int): Int {
        if (count <= 0) return 0
        require(start >= 0 && count <= target.size - start) { "파일을 읽을 수 없습니다. 파일을 다시 선택해 주세요." }
        if (prefixOffset < prefixCount) {
            val copy = minOf(count, prefixCount - prefixOffset)
            prefix.copyInto(target, start, prefixOffset, prefixOffset + copy)
            prefixOffset += copy
            return copy
        }
        return target.usePinned { pinned ->
            var result: Int
            while (true) {
                checkActive()
                val bytesRead = read(descriptor, pinned.addressOf(start), minOf(count, FILE_CHUNK_BYTES).toULong())
                if (bytesRead < 0L && errno == EINTR) continue
                require(bytesRead >= 0L) { "파일을 읽을 수 없습니다. 파일을 다시 선택해 주세요." }
                result = if (bytesRead == 0L) -1 else bytesRead.toInt()
                break
            }
            result
        }
    }

    fun readByte(): Int {
        if (prefixOffset < prefixCount) return prefix[prefixOffset++].toInt() and 0xff
        val bytesRead = readChunk(singleByte, 0, 1)
        return if (bytesRead < 0) -1 else singleByte[0].toInt() and 0xff
    }

    fun readUpTo(target: ByteArray, count: Int): Int {
        var offset = 0
        while (offset < count) {
            val bytesRead = readChunk(target, offset, count - offset)
            if (bytesRead < 0) break
            offset += bytesRead
        }
        return offset
    }

    fun readExact(target: ByteArray, count: Int) {
        var offset = 0
        while (offset < count) {
            val bytesRead = readChunk(target, offset, count - offset)
            require(bytesRead > 0) { "파일을 읽는 중에 길이가 바뀌었습니다. 파일을 다시 선택해 주세요." }
            offset += bytesRead
        }
    }

    fun discardExact(count: Int, scratch: ByteArray) {
        var remaining = count
        while (remaining > 0) {
            val bytesRead = readChunk(scratch, 0, minOf(remaining, scratch.size))
            require(bytesRead > 0) { "파일을 읽는 중에 길이가 바뀌었습니다. 파일을 다시 선택해 주세요." }
            remaining -= bytesRead
        }
    }
}

private fun readFile(path: String, maxBytes: Int, checkActive: () -> Unit): ByteArray = memScoped {
    val descriptor = open(path, O_RDONLY)
    require(descriptor >= 0) { "선택한 파일을 열 수 없습니다." }
    try {
        val metadata = alloc<stat>()
        require(fstat(descriptor, metadata.ptr) == 0 && (metadata.st_mode.toInt() and S_IFMT) == S_IFREG) {
            "파일을 읽을 수 없습니다. 파일을 다시 선택해 주세요."
        }
        val size = metadata.st_size
        require(size in 0..maxBytes.toLong()) { AUDIO_TOO_LARGE_MESSAGE }
        val bytes = ByteArray(size.toInt())
        var position = 0
        bytes.usePinned { pinned ->
            while (position < bytes.size) {
                checkActive()
                val count = read(descriptor, pinned.addressOf(position), minOf(bytes.size - position, FILE_CHUNK_BYTES).toULong())
                if (count < 0 && errno == EINTR) continue
                require(count > 0) { "파일을 읽는 중에 길이가 바뀌었습니다. 파일을 다시 선택해 주세요." }
                position += count.toInt()
            }
        }
        bytes
    } finally {
        closeFile(descriptor)
    }
}

private fun writeAll(descriptor: Int, bytes: ByteArray, checkActive: () -> Unit): Boolean = bytes.usePinned { pinned ->
    var position = 0
    while (position < bytes.size) {
        checkActive()
        val count = write(descriptor, pinned.addressOf(position), minOf(bytes.size - position, FILE_CHUNK_BYTES).toULong())
        if (count < 0 && errno == EINTR) continue
        if (count <= 0) return@usePinned false
        position += count.toInt()
    }
    true
}

private fun decodePcm16(bytes: ByteArray): ShortArray = ShortArray(bytes.size / Short.SIZE_BYTES) { index ->
    val offset = index * Short.SIZE_BYTES
    ((bytes[offset].toInt() and 0xff) or (bytes[offset + 1].toInt() shl 8)).toShort()
}
