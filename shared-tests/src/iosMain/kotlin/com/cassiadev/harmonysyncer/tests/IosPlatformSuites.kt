@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlin.concurrent.atomics.ExperimentalAtomicApi::class)

package com.cassiadev.harmonysyncer.tests

import com.cassiadev.harmonysyncer.IosMetronomeSettings
import com.cassiadev.harmonysyncer.audio.CaptureRing
import com.cassiadev.harmonysyncer.audio.IosAudioRepository
import com.cassiadev.harmonysyncer.audio.LoadedAudioFile
import com.cassiadev.harmonysyncer.audio.MetronomeSettings
import com.cassiadev.harmonysyncer.audio.PcmClip
import com.cassiadev.harmonysyncer.audio.TakeDraft
import com.cassiadev.harmonysyncer.audio.encodeWavPcm16
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.set
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.runBlocking
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPCMFormatInt16
import platform.AVFAudio.AVAudioTime
import platform.Foundation.NSBundle
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDefaults
import platform.posix.EINTR
import platform.posix.O_CREAT
import platform.posix.O_RDONLY
import platform.posix.O_TRUNC
import platform.posix.O_WRONLY
import platform.posix.S_IRUSR
import platform.posix.S_IWUSR
import platform.posix.close
import platform.posix.errno
import platform.posix.fstat
import platform.posix.open
import platform.posix.read
import platform.posix.stat
import platform.posix.truncate
import platform.posix.write

internal object IosPlatformSuites {
    private val fileManager = NSFileManager.defaultManager

    val m4aImportTests: List<NamedTest> = M4aImportContract(
        object : M4aImportTestAdapter {
            override suspend fun withFixture(
                fixtureName: String,
                suffix: String,
                block: suspend (FixtureFile) -> Unit,
            ) {
                val stem = fixtureName.substringBeforeLast('.')
                val ext = fixtureName.substringAfterLast('.', "")
                val bundledPath = checkNotNull(
                    NSBundle.mainBundle.pathForResource(stem, ofType = ext, inDirectory = "audio"),
                ) { "Missing bundled test fixture audio/$fixtureName" }
                val dir = createTempDir("m4a-import")
                val fileName = "import-${NSUUID().UUIDString}$suffix"
                val filePath = "$dir/$fileName"
                val repository = IosAudioRepository()
                try {
                    check(fileManager.copyItemAtPath(bundledPath, toPath = filePath, error = null)) {
                        "Failed to copy fixture $bundledPath to $filePath"
                    }
                    val url = NSURL.fileURLWithPath(filePath)
                    block(
                        object : FixtureFile {
                            override val displayName: String = fileName
                            override suspend fun load(): LoadedAudioFile = repository.load(url)
                            override fun readBytes(): ByteArray = readAllBytes(filePath)
                            override fun writeBytes(bytes: ByteArray) = writeAllBytes(filePath, bytes)
                            override fun setFileLength(length: Long) {
                                check(truncate(filePath, length) == 0) { "truncate($filePath, $length) failed: errno=$errno" }
                            }
                        },
                    )
                } finally {
                    fileManager.removeItemAtPath(dir, error = null)
                }
            }
        },
    ).tests

    val metronomeSettingsTests: List<NamedTest> = MetronomeSettingsContract(
        object : MetronomeSettingsTestAdapter {
            private val suiteName = "com.cassiadev.harmonysyncer.tests.metronome.${NSUUID().UUIDString}"
            private val defaults = checkNotNull(NSUserDefaults(suiteName = suiteName))
            private val store = IosMetronomeSettings(defaults)

            override fun clear() {
                defaults.removePersistentDomainForName(suiteName)
            }

            override fun save(settings: MetronomeSettings) = store.save(settings)

            override fun load(): MetronomeSettings = store.load()

            override fun putRawInt(key: String, value: Int) {
                defaults.setInteger(value.toLong(), forKey = "metronome.$key")
            }

            override fun putRawBoolean(key: String, value: Boolean) {
                defaults.setBool(value, forKey = "metronome.$key")
            }

            override fun putRawString(key: String, value: String) {
                defaults.setObject(value, forKey = "metronome.$key")
            }
        },
    ).tests

    val bundledSampleTests: List<NamedTest> = BundledSampleContract {
        IosAudioRepository().loadSamplePair()
    }.tests

    val recordingStorageTests: List<NamedTest> = RecordingStorageContract(
        object : RecordingStorageTestAdapter {
            override suspend fun withSandbox(block: suspend (RecordingStorageSandbox) -> Unit) {
                withIosAudioRepositorySandbox { repository, documentsDir, draftsDir ->
                    block(
                        object : RecordingStorageSandbox {
                            override fun openDraft(baseName: String, sampleRate: Int): TakeDraft? =
                                repository.openDraft(baseName, sampleRate)

                            override suspend fun savePublished(displayName: String, wav: ByteArray) =
                                repository.save(displayName, wav)

                            override suspend fun recover(): Int = repository.recover()

                            override fun listPublishedNames(): Set<String> =
                                fileManager.contentsOfDirectoryAtPath(documentsDir, error = null)
                                    .orEmpty().filterIsInstance<String>().toSet()

                            override suspend fun loadPublishedClip(displayName: String): PcmClip =
                                repository.load(NSURL.fileURLWithPath("$documentsDir/$displayName")).clip

                            override fun writeRawDraftFile(fileName: String, bytes: ByteArray) =
                                writeAllBytes("$draftsDir/$fileName", bytes)

                            override fun draftFileExists(fileName: String): Boolean =
                                fileManager.fileExistsAtPath("$draftsDir/$fileName")
                        },
                    )
                }
            }
        },
    ).tests + listOf(
        NamedTest("iosDuplicateSaveAddsNumericSuffixWithoutOverwriting", ::iosDuplicateSaveAddsNumericSuffixWithoutOverwriting),
        NamedTest("iosRecoveryIsIdempotentWhenIdenticalWavAlreadyPublished", ::iosRecoveryIsIdempotentWhenIdenticalWavAlreadyPublished),
        NamedTest("iosFailedRecoveryKeepsDraftOnDiskAndAllowsRetry", ::iosFailedRecoveryKeepsDraftOnDiskAndAllowsRetry),
        NamedTest("iosOpenDraftAvoidsCollisionWithExistingPublishedWav", ::iosOpenDraftAvoidsCollisionWithExistingPublishedWav),
    )

    val captureRingTests: List<NamedTest> = listOf(
        NamedTest("contiguousBuffersReadBackAndRecordMeasuredStamp", ::contiguousBuffersReadBackAndRecordMeasuredStamp),
        NamedTest("sampleTimeDiscontinuityInterruptsCapture", ::sampleTimeDiscontinuityInterruptsCapture),
        NamedTest("hostTimeGapOver25msInterruptsCapture", ::hostTimeGapOver25msInterruptsCapture),
        NamedTest("untimedBufferProjectsClocksForwardForFollowingBuffers", ::untimedBufferProjectsClocksForwardForFollowingBuffers),
        NamedTest("ringOverflowInterruptsCaptureInsteadOfDroppingFrames", ::ringOverflowInterruptsCaptureInsteadOfDroppingFrames),
        NamedTest("ringBufferWrapsAroundSamplesBoundaryWithoutCorruptingData", ::ringBufferWrapsAroundSamplesBoundaryWithoutCorruptingData),
        NamedTest("stereoFloatBufferDownmixesToMonoAverage", ::stereoFloatBufferDownmixesToMonoAverage),
        NamedTest("int16BufferReadsSamplesDirectly", ::int16BufferReadsSamplesDirectly),
    )

    private fun iosDuplicateSaveAddsNumericSuffixWithoutOverwriting() = runBlocking {
        withIosAudioRepositorySandbox { repository, documentsDir, _ ->
            val first = encodeWavPcm16(PcmClip(shortArrayOf(10, 20), 48_000))
            val second = encodeWavPcm16(PcmClip(shortArrayOf(30, 40), 48_000))
            repository.save("take.wav", first)
            repository.save("take.wav", second)

            val names = fileManager.contentsOfDirectoryAtPath(documentsDir, error = null)
                .orEmpty().filterIsInstance<String>().toSet()
            assertEquals(setOf("take.wav", "take-2.wav"), names)
            assertContentEquals(shortArrayOf(10, 20), repository.load(NSURL.fileURLWithPath("$documentsDir/take.wav")).clip.samples)
            assertContentEquals(shortArrayOf(30, 40), repository.load(NSURL.fileURLWithPath("$documentsDir/take-2.wav")).clip.samples)
        }
    }

    private fun iosRecoveryIsIdempotentWhenIdenticalWavAlreadyPublished() = runBlocking {
        withIosAudioRepositorySandbox { repository, documentsDir, draftsDir ->
            val samples = shortArrayOf(11, -22, 33)
            repository.save("take.wav", encodeWavPcm16(PcmClip(samples, 48_000)))
            val raw = ByteArray(samples.size * Short.SIZE_BYTES)
            for (index in samples.indices) {
                val value = samples[index].toInt()
                raw[index * 2] = value.toByte()
                raw[index * 2 + 1] = (value shr 8).toByte()
            }
            writeAllBytes("$draftsDir/take@48000.pcm", raw)

            assertEquals(1, repository.recover())
            val names = fileManager.contentsOfDirectoryAtPath(documentsDir, error = null)
                .orEmpty().filterIsInstance<String>().toSet()
            assertEquals(setOf("take.wav"), names)
            assertFalse(fileManager.fileExistsAtPath("$draftsDir/take@48000.pcm"))
        }
    }

    private fun iosFailedRecoveryKeepsDraftOnDiskAndAllowsRetry() = runBlocking {
        val root = createTempDir("ios-failed-recovery")
        val documentsPath = "$root/documents"
        val draftsDir = "$root/drafts"
        check(fileManager.createDirectoryAtPath(draftsDir, withIntermediateDirectories = true, attributes = null, error = null))
        try {
            // Blocking documentsPath with a regular file makes publish() fail on renamex_np (ENOTDIR).
            writeAllBytes(documentsPath, byteArrayOf(0))
            val samples = shortArrayOf(123, -456, 789)
            val raw = ByteArray(samples.size * Short.SIZE_BYTES)
            for (index in samples.indices) {
                val value = samples[index].toInt()
                raw[index * 2] = value.toByte()
                raw[index * 2 + 1] = (value shr 8).toByte()
            }
            val draftPath = "$draftsDir/fail@48000.pcm"
            writeAllBytes(draftPath, raw)
            val repository = IosAudioRepository(documentsDirectory = documentsPath, draftsDirectory = draftsDir)

            assertEquals(0, repository.recover())
            assertTrue(fileManager.fileExistsAtPath(draftPath))
            assertContentEquals(raw, readAllBytes(draftPath))

            // Once the documents directory is usable again, the preserved draft recovers cleanly.
            check(fileManager.removeItemAtPath(documentsPath, error = null))
            check(fileManager.createDirectoryAtPath(documentsPath, withIntermediateDirectories = true, attributes = null, error = null))
            assertEquals(1, repository.recover())
            assertFalse(fileManager.fileExistsAtPath(draftPath))
            assertContentEquals(samples, repository.load(NSURL.fileURLWithPath("$documentsPath/fail.wav")).clip.samples)
        } finally {
            fileManager.removeItemAtPath(root, error = null)
        }
    }

    private fun iosOpenDraftAvoidsCollisionWithExistingPublishedWav() = runBlocking {
        withIosAudioRepositorySandbox { repository, documentsDir, draftsDir ->
            val existing = shortArrayOf(10, 20)
            val fresh = shortArrayOf(30, 40)
            repository.save("take.wav", encodeWavPcm16(PcmClip(existing, 48_000)))

            val draft = checkNotNull(repository.openDraft("take", 48_000))
            try {
                assertEquals("take-2.wav", draft.displayName)
                assertTrue(fileManager.fileExistsAtPath("$draftsDir/take-2@48000.pcm"))
                assertFalse(fileManager.fileExistsAtPath("$draftsDir/take@48000.pcm"))
                assertTrue(draft.append(fresh, 0, fresh.size))
                draft.close()
            } finally {
                draft.release()
            }

            assertEquals(1, repository.recover())
            val names = fileManager.contentsOfDirectoryAtPath(documentsDir, error = null)
                .orEmpty().filterIsInstance<String>().toSet()
            assertEquals(setOf("take.wav", "take-2.wav"), names)
            assertContentEquals(existing, repository.load(NSURL.fileURLWithPath("$documentsDir/take.wav")).clip.samples)
            assertContentEquals(fresh, repository.load(NSURL.fileURLWithPath("$documentsDir/take-2.wav")).clip.samples)
        }
    }

    private fun contiguousBuffersReadBackAndRecordMeasuredStamp() {
        val rate = 48_000
        val ring = CaptureRing(rate)
        val t0 = AVAudioTime.hostTimeForSeconds(10.0)
        val t1 = AVAudioTime.hostTimeForSeconds(10.0 + 480.0 / rate)

        ring.offer(makeFloatBuffer(rate, 480, 0.25f), AVAudioTime(hostTime = t0, sampleTime = 0L, atRate = rate.toDouble()))
        ring.offer(makeFloatBuffer(rate, 480, -0.25f), AVAudioTime(hostTime = t1, sampleTime = 480L, atRate = rate.toDouble()))

        assertFalse(ring.interrupted.load())
        assertNotNull(ring.measuredStamp.load())
        val out = ShortArray(960)
        assertEquals(960, ring.readAvailable(out, 0, out.size))
        assertEquals(8_192.toShort(), out[0])
        assertEquals((-8_192).toShort(), out[480])
    }

    private fun sampleTimeDiscontinuityInterruptsCapture() {
        val rate = 48_000
        val ring = CaptureRing(rate)
        val t0 = AVAudioTime.hostTimeForSeconds(10.0)
        val t1 = AVAudioTime.hostTimeForSeconds(10.0 + 480.0 / rate)

        ring.offer(makeFloatBuffer(rate, 480, 0.1f), AVAudioTime(hostTime = t0, sampleTime = 0L, atRate = rate.toDouble()))
        ring.offer(makeFloatBuffer(rate, 480, 0.1f), AVAudioTime(hostTime = t1, sampleTime = 500L, atRate = rate.toDouble()))

        assertTrue(ring.interrupted.load())
    }

    private fun hostTimeGapOver25msInterruptsCapture() {
        val rate = 48_000
        val ring = CaptureRing(rate)
        val t0 = AVAudioTime.hostTimeForSeconds(10.0)
        // Contiguous sampleTime, but hostTime jumped by 40 ms (> 25 ms threshold).
        val t1 = AVAudioTime.hostTimeForSeconds(10.0 + 480.0 / rate + 0.040)

        ring.offer(makeFloatBuffer(rate, 480, 0.1f), AVAudioTime(hostTime = t0, sampleTime = 0L, atRate = rate.toDouble()))
        ring.offer(makeFloatBuffer(rate, 480, 0.1f), AVAudioTime(hostTime = t1, sampleTime = 480L, atRate = rate.toDouble()))

        assertTrue(ring.interrupted.load())
    }

    private fun untimedBufferProjectsClocksForwardForFollowingBuffers() {
        val rate = 48_000
        val ring = CaptureRing(rate)
        val t0 = AVAudioTime.hostTimeForSeconds(10.0)
        val t2Contiguous = AVAudioTime.hostTimeForSeconds(10.0 + 960.0 / rate)

        ring.offer(makeFloatBuffer(rate, 480, 0.1f), AVAudioTime(hostTime = t0, sampleTime = 0L, atRate = rate.toDouble()))
        ring.offer(makeFloatBuffer(rate, 480, 0.1f), null)
        ring.offer(makeFloatBuffer(rate, 480, 0.1f), AVAudioTime(hostTime = t2Contiguous, sampleTime = 960L, atRate = rate.toDouble()))
        assertFalse(ring.interrupted.load())

        // Now an untimed buffer followed by a 40 ms host-clock jump must still be caught.
        val t4Jumped = AVAudioTime.hostTimeForSeconds(10.0 + 1_920.0 / rate + 0.040)
        ring.offer(makeFloatBuffer(rate, 480, 0.1f), null)
        ring.offer(makeFloatBuffer(rate, 480, 0.1f), AVAudioTime(hostTime = t4Jumped, sampleTime = 1_920L, atRate = rate.toDouble()))
        assertTrue(ring.interrupted.load())
    }

    private fun ringOverflowInterruptsCaptureInsteadOfDroppingFrames() {
        val rate = 8_000
        val ring = CaptureRing(rate)
        ring.offer(makeFloatBuffer(rate, 4_000, 0.1f), null)
        assertFalse(ring.interrupted.load())
        ring.offer(makeFloatBuffer(rate, 4_001, 0.1f), null)
        assertTrue(ring.interrupted.load())
    }

    private fun ringBufferWrapsAroundSamplesBoundaryWithoutCorruptingData() {
        val rate = 8_000
        val ring = CaptureRing(rate)
        val firstBatch = ShortArray(6_000) { (it - 3_000).toShort() }
        val secondBatch = ShortArray(6_000) { (10_000 + it).toShort() }

        ring.offer(makeInt16Buffer(rate, firstBatch), null)
        val head = ShortArray(5_000)
        assertEquals(5_000, ring.readAvailable(head, 0, head.size))
        assertContentEquals(firstBatch.copyOfRange(0, 5_000), head)

        // Second write crosses the 8,000-sample backing array boundary (indices 6,000..7,999 then 0..3,999).
        ring.offer(makeInt16Buffer(rate, secondBatch), null)
        assertFalse(ring.interrupted.load())
        val tail = ShortArray(7_000)
        assertEquals(7_000, ring.readAvailable(tail, 0, tail.size))
        assertContentEquals(firstBatch.copyOfRange(5_000, 6_000) + secondBatch, tail)
        assertTrue(ring.isEmpty)
    }

    private fun stereoFloatBufferDownmixesToMonoAverage() {
        val rate = 48_000
        val ring = CaptureRing(rate)
        val format = AVAudioFormat(standardFormatWithSampleRate = rate.toDouble(), channels = 2u)
        val buffer = AVAudioPCMBuffer(format, frameCapacity = 4u)
        val left = checkNotNull(buffer.floatChannelData?.get(0))
        val right = checkNotNull(buffer.floatChannelData?.get(1))
        for (index in 0 until 4) {
            left[index] = 0.5f
            right[index] = 0.1f
        }
        buffer.frameLength = 4u

        ring.offer(buffer, null)
        assertFalse(ring.interrupted.load())
        val out = ShortArray(4)
        assertEquals(4, ring.readAvailable(out, 0, out.size))
        // Average of (0.5 * 32768) and (0.1 * 32768) is 0.3 * 32768 = 9830.4 -> 9830.
        assertContentEquals(shortArrayOf(9_830, 9_830, 9_830, 9_830), out)
    }

    private fun int16BufferReadsSamplesDirectly() {
        val rate = 48_000
        val ring = CaptureRing(rate)
        val expected = shortArrayOf(Short.MIN_VALUE, -1_234, 0, 5_678, Short.MAX_VALUE)

        ring.offer(makeInt16Buffer(rate, expected), null)
        assertFalse(ring.interrupted.load())
        val out = ShortArray(expected.size)
        assertEquals(expected.size, ring.readAvailable(out, 0, out.size))
        assertContentEquals(expected, out)
    }

    private fun makeInt16Buffer(sampleRate: Int, samples: ShortArray): AVAudioPCMBuffer {
        val format = AVAudioFormat(
            commonFormat = AVAudioPCMFormatInt16,
            sampleRate = sampleRate.toDouble(),
            channels = 1u,
            interleaved = false,
        )
        val buffer = AVAudioPCMBuffer(format, frameCapacity = samples.size.toUInt())
        val channel = checkNotNull(buffer.int16ChannelData?.get(0))
        for (index in samples.indices) channel[index] = samples[index]
        buffer.frameLength = samples.size.toUInt()
        return buffer
    }

    private fun makeFloatBuffer(sampleRate: Int, frames: Int, value: Float): AVAudioPCMBuffer {
        val format = AVAudioFormat(standardFormatWithSampleRate = sampleRate.toDouble(), channels = 1u)
        val buffer = AVAudioPCMBuffer(format, frameCapacity = frames.toUInt())
        val channel = checkNotNull(buffer.floatChannelData?.get(0))
        for (index in 0 until frames) channel[index] = value
        buffer.frameLength = frames.toUInt()
        return buffer
    }

    private suspend fun withIosAudioRepositorySandbox(
        block: suspend (repository: IosAudioRepository, documentsDir: String, draftsDir: String) -> Unit,
    ) {
        val root = createTempDir("ios-audio-repository")
        val documentsDir = "$root/documents"
        val draftsDir = "$root/drafts"
        check(fileManager.createDirectoryAtPath(documentsDir, withIntermediateDirectories = true, attributes = null, error = null))
        check(fileManager.createDirectoryAtPath(draftsDir, withIntermediateDirectories = true, attributes = null, error = null))
        try {
            block(IosAudioRepository(documentsDirectory = documentsDir, draftsDirectory = draftsDir), documentsDir, draftsDir)
        } finally {
            fileManager.removeItemAtPath(root, error = null)
        }
    }

    private fun createTempDir(prefix: String): String {
        val dir = "${NSTemporaryDirectory().trimEnd('/')}/$prefix-${NSUUID().UUIDString}"
        check(fileManager.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = null, error = null)) {
            "Failed to create temp directory $dir"
        }
        return dir
    }

    private fun readAllBytes(path: String): ByteArray = memScoped {
        val fd = open(path, O_RDONLY)
        check(fd >= 0) { "open($path) failed: errno=$errno" }
        try {
            val info = alloc<stat>()
            check(fstat(fd, info.ptr) == 0) { "fstat($path) failed: errno=$errno" }
            val result = ByteArray(info.st_size.toInt())
            var offset = 0
            result.usePinned { pinned ->
                while (offset < result.size) {
                    val n = read(fd, pinned.addressOf(offset), (result.size - offset).toULong())
                    if (n < 0L && errno == EINTR) continue
                    check(n > 0L) { "Unexpected EOF reading $path" }
                    offset += n.toInt()
                }
            }
            result
        } finally {
            close(fd)
        }
    }

    private fun writeAllBytes(path: String, bytes: ByteArray) {
        val fd = open(path, O_WRONLY or O_CREAT or O_TRUNC, S_IRUSR or S_IWUSR)
        check(fd >= 0) { "open($path) for write failed: errno=$errno" }
        try {
            if (bytes.isEmpty()) return
            var offset = 0
            bytes.usePinned { pinned ->
                while (offset < bytes.size) {
                    val n = write(fd, pinned.addressOf(offset), (bytes.size - offset).toULong())
                    if (n < 0L && errno == EINTR) continue
                    check(n > 0L) { "write($path) failed: errno=$errno" }
                    offset += n.toInt()
                }
            }
        } finally {
            close(fd)
        }
    }
}
