package com.cassiadev.harmonysyncer.tests

import com.cassiadev.harmonysyncer.audio.PcmClip
import com.cassiadev.harmonysyncer.audio.TakeDraft
import com.cassiadev.harmonysyncer.audio.encodeWavPcm16
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

interface RecordingStorageSandbox {
    fun openDraft(baseName: String, sampleRate: Int): TakeDraft?
    suspend fun savePublished(displayName: String, wav: ByteArray)
    suspend fun recover(): Int
    fun listPublishedNames(): Set<String>
    suspend fun loadPublishedClip(displayName: String): PcmClip
    fun writeRawDraftFile(fileName: String, bytes: ByteArray)
    fun draftFileExists(fileName: String): Boolean
}

interface RecordingStorageTestAdapter {
    suspend fun withSandbox(block: suspend (RecordingStorageSandbox) -> Unit)
}

/** Shared draft persistence, collision avoidance, recovery, and WAV publish contract for Android and iOS. */
class RecordingStorageContract(private val adapter: RecordingStorageTestAdapter) {
    val tests: List<NamedTest> = listOf(
        NamedTest("appendedSamplesRecoverIntoPublishedWavAndDeleteDraft", ::appendedSamplesRecoverIntoPublishedWavAndDeleteDraft),
        NamedTest("doesNotOverwriteAnExistingDraft", ::doesNotOverwriteAnExistingDraft),
        NamedTest("claimedDraftsAreSkippedUntilReleased", ::claimedDraftsAreSkippedUntilReleased),
        NamedTest("ignoresUnparseableDraftNamesAndLeavesThemOnDisk", ::ignoresUnparseableDraftNamesAndLeavesThemOnDisk),
        NamedTest("dropsTrailingOddByteOnRecovery", ::dropsTrailingOddByteOnRecovery),
        NamedTest("emptyOrSingleByteDraftPublishesNothingAndIsRemoved", ::emptyOrSingleByteDraftPublishesNothingAndIsRemoved),
        NamedTest("appendAfterCloseFailsAndMarksDraftBroken", ::appendAfterCloseFailsAndMarksDraftBroken),
        NamedTest("savedWavRoundTripsThroughLoader", ::savedWavRoundTripsThroughLoader),
    )

    fun appendedSamplesRecoverIntoPublishedWavAndDeleteDraft() = runBlocking {
        adapter.withSandbox { sandbox ->
            val draft = checkNotNull(sandbox.openDraft("HarmonySyncer-A-20261026-153012", 48_000))
            try {
                assertTrue(sandbox.draftFileExists("HarmonySyncer-A-20261026-153012@48000.pcm"))
                assertEquals("HarmonySyncer-A-20261026-153012.wav", draft.displayName)
                assertTrue(draft.append(shortArrayOf(9, 1, -2, 3), 1, 3))
                draft.close()
            } finally {
                draft.release()
            }

            assertEquals(1, sandbox.recover())
            assertFalse(sandbox.draftFileExists("HarmonySyncer-A-20261026-153012@48000.pcm"))
            assertEquals(setOf("HarmonySyncer-A-20261026-153012.wav"), sandbox.listPublishedNames())
            val clip = sandbox.loadPublishedClip("HarmonySyncer-A-20261026-153012.wav")
            assertContentEquals(shortArrayOf(1, -2, 3), clip.samples)
            assertEquals(48_000, clip.sampleRate)
        }
    }

    fun doesNotOverwriteAnExistingDraft() = runBlocking {
        adapter.withSandbox { sandbox ->
            val first = checkNotNull(sandbox.openDraft("take", 48_000))
            var second: TakeDraft? = null
            try {
                assertTrue(first.append(shortArrayOf(5), 0, 1))
                first.close()

                val created = checkNotNull(sandbox.openDraft("take", 48_000))
                second = created
                assertEquals("take-2.wav", created.displayName)
                assertTrue(created.append(shortArrayOf(9), 0, 1))
                created.close()
            } finally {
                first.release()
                second?.release()
            }

            assertEquals(2, sandbox.recover())
            assertEquals(setOf("take.wav", "take-2.wav"), sandbox.listPublishedNames())
            assertContentEquals(shortArrayOf(5), sandbox.loadPublishedClip("take.wav").samples)
            assertContentEquals(shortArrayOf(9), sandbox.loadPublishedClip("take-2.wav").samples)
        }
    }

    fun claimedDraftsAreSkippedUntilReleased() = runBlocking {
        adapter.withSandbox { sandbox ->
            val draft = checkNotNull(sandbox.openDraft("take", 8_000))
            try {
                assertTrue(draft.append(shortArrayOf(7), 0, 1))
                draft.close()

                assertEquals(0, sandbox.recover())
                assertTrue(sandbox.draftFileExists("take@8000.pcm"))
            } finally {
                draft.release()
            }

            assertEquals(1, sandbox.recover())
            assertEquals(setOf("take.wav"), sandbox.listPublishedNames())
            assertFalse(sandbox.draftFileExists("take@8000.pcm"))
        }
    }

    fun ignoresUnparseableDraftNamesAndLeavesThemOnDisk() = runBlocking {
        adapter.withSandbox { sandbox ->
            val names = listOf("junk.pcm", "x@abc.pcm", "x@0.pcm", "x@999999.pcm")
            for (name in names) sandbox.writeRawDraftFile(name, byteArrayOf(1, 0))

            assertEquals(0, sandbox.recover())
            assertTrue(sandbox.listPublishedNames().isEmpty())
            for (name in names) assertTrue(sandbox.draftFileExists(name), name)
        }
    }

    fun dropsTrailingOddByteOnRecovery() = runBlocking {
        adapter.withSandbox { sandbox ->
            sandbox.writeRawDraftFile("x@8000.pcm", byteArrayOf(1, 0, 2))

            assertEquals(1, sandbox.recover())
            val clip = sandbox.loadPublishedClip("x.wav")
            assertContentEquals(shortArrayOf(1), clip.samples)
            assertEquals(8_000, clip.sampleRate)
            assertFalse(sandbox.draftFileExists("x@8000.pcm"))
        }
    }

    fun emptyOrSingleByteDraftPublishesNothingAndIsRemoved() = runBlocking {
        adapter.withSandbox { sandbox ->
            sandbox.writeRawDraftFile("empty@8000.pcm", ByteArray(0))
            sandbox.writeRawDraftFile("odd@8000.pcm", byteArrayOf(7))

            assertEquals(0, sandbox.recover())
            assertTrue(sandbox.listPublishedNames().isEmpty())
            assertFalse(sandbox.draftFileExists("empty@8000.pcm"))
            assertFalse(sandbox.draftFileExists("odd@8000.pcm"))
        }
    }

    fun appendAfterCloseFailsAndMarksDraftBroken() = runBlocking {
        adapter.withSandbox { sandbox ->
            val draft = checkNotNull(sandbox.openDraft("take", 8_000))
            try {
                assertTrue(draft.isIntact)
                draft.close()
                assertFalse(draft.append(shortArrayOf(1), 0, 1))
                assertFalse(draft.isIntact)
            } finally {
                draft.delete()
                draft.release()
            }
        }
    }

    fun savedWavRoundTripsThroughLoader() = runBlocking {
        adapter.withSandbox { sandbox ->
            val samples = shortArrayOf(1, -2, 3, Short.MIN_VALUE, Short.MAX_VALUE)
            val name = "HarmonySyncer-roundtrip.wav"
            sandbox.savePublished(name, encodeWavPcm16(PcmClip(samples, 48_000)))

            val clip = sandbox.loadPublishedClip(name)
            assertEquals(48_000, clip.sampleRate)
            assertContentEquals(samples, clip.samples)
        }
    }
}
