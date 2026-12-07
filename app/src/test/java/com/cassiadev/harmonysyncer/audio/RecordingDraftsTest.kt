package com.cassiadev.harmonysyncer.audio

import com.cassiadev.harmonysyncer.tests.RecordingStorageContract
import com.cassiadev.harmonysyncer.tests.RecordingStorageSandbox
import com.cassiadev.harmonysyncer.tests.RecordingStorageTestAdapter
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RecordingDraftsTest {
    @get:Rule val folder = TemporaryFolder()

    private val shared = RecordingStorageContract(
        object : RecordingStorageTestAdapter {
            override suspend fun withSandbox(block: suspend (RecordingStorageSandbox) -> Unit) {
                val root = folder.newFolder()
                val draftsDir = File(root, "drafts").apply { mkdirs() }
                val publishedDir = File(root, "published").apply { mkdirs() }
                val drafts = RecordingDrafts(draftsDir)
                block(
                    object : RecordingStorageSandbox {
                        override fun openDraft(baseName: String, sampleRate: Int): TakeDraft? =
                            drafts.create(baseName, sampleRate)

                        override suspend fun savePublished(displayName: String, wav: ByteArray) {
                            File(publishedDir, displayName).writeBytes(wav)
                        }

                        override suspend fun recover(): Int = saveLeftoverDrafts(drafts) { name, wav ->
                            File(publishedDir, name).writeBytes(wav)
                        }

                        override fun listPublishedNames(): Set<String> =
                            publishedDir.list().orEmpty().toSet()

                        override suspend fun loadPublishedClip(displayName: String): PcmClip =
                            File(publishedDir, displayName).inputStream().use { readWavPcm16(it) }

                        override fun writeRawDraftFile(fileName: String, bytes: ByteArray) {
                            File(draftsDir, fileName).writeBytes(bytes)
                        }

                        override fun draftFileExists(fileName: String): Boolean =
                            File(draftsDir, fileName).isFile
                    },
                )
            }
        },
    )

    @Test fun `appended samples load back`() = shared.appendedSamplesRecoverIntoPublishedWavAndDeleteDraft()
    @Test fun `does not overwrite an existing draft`() = shared.doesNotOverwriteAnExistingDraft()
    @Test fun `claimed drafts are skipped until released`() = shared.claimedDraftsAreSkippedUntilReleased()
    @Test fun `ignores names it cannot parse`() = shared.ignoresUnparseableDraftNamesAndLeavesThemOnDisk()
    @Test fun `drops a trailing odd byte`() = shared.dropsTrailingOddByteOnRecovery()
    @Test fun `an empty draft loads no clip`() = shared.emptyOrSingleByteDraftPublishesNothingAndIsRemoved()
    @Test fun `append after close fails and marks the draft broken`() = shared.appendAfterCloseFailsAndMarksDraftBroken()
    @Test fun `saved wav round trips through loader`() = shared.savedWavRoundTripsThroughLoader()

    @Test
    fun `recovery saves, deletes saved drafts and keeps failed ones`() = runTest {
        File(folder.root, "ok@8000.pcm").writeBytes(encodeLittleEndian(1, 2))
        File(folder.root, "fail@8000.pcm").writeBytes(encodeLittleEndian(3))
        File(folder.root, "empty@8000.pcm").writeBytes(ByteArray(0))
        val drafts = RecordingDrafts(folder.root)
        val saved = mutableMapOf<String, ByteArray>()

        val count = saveLeftoverDrafts(drafts) { name, wav ->
            check(name != "fail.wav") { "storage full" }
            saved[name] = wav
        }

        assertEquals(1, count)
        assertEquals(setOf("ok.wav"), saved.keys)
        assertArrayEquals(shortArrayOf(1, 2), readWavPcm16(saved.getValue("ok.wav").inputStream()).samples)
        assertFalse(File(folder.root, "ok@8000.pcm").exists())
        assertFalse(File(folder.root, "empty@8000.pcm").exists())
        assertTrue(File(folder.root, "fail@8000.pcm").isFile)
        assertEquals(listOf("fail.wav"), drafts.claimLeftovers().map { it.displayName })
    }

    private fun encodeLittleEndian(vararg samples: Short): ByteArray {
        val bytes = ByteBuffer.allocate(samples.size * Short.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        bytes.asShortBuffer().put(samples)
        return bytes.array()
    }
}
