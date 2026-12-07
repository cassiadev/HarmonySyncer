package com.cassiadev.harmonysyncer.audio

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.cassiadev.harmonysyncer.tests.FixtureFile
import com.cassiadev.harmonysyncer.tests.M4aImportContract
import com.cassiadev.harmonysyncer.tests.M4aImportTestAdapter
import java.io.File
import java.io.RandomAccessFile
import org.junit.Test

/** Real AAC fixtures exercise the document loader, Android decoder and mono mix through the shared contract. */
class M4aImportDeviceTest {
    private val shared = M4aImportContract(
        object : M4aImportTestAdapter {
            override suspend fun withFixture(fixtureName: String, suffix: String, block: suspend (FixtureFile) -> Unit) {
                val instrumentation = InstrumentationRegistry.getInstrumentation()
                val loader = AudioFileLoader(instrumentation.targetContext.contentResolver)
                val file = File.createTempFile("import-", suffix, instrumentation.targetContext.cacheDir)
                try {
                    instrumentation.context.assets.open("audio/$fixtureName").use { input ->
                        file.outputStream().use { input.copyTo(it) }
                    }
                    block(
                        object : FixtureFile {
                            override val displayName: String = file.name
                            override suspend fun load(): LoadedAudioFile = loader.load(Uri.fromFile(file))
                            override fun readBytes(): ByteArray = file.readBytes()
                            override fun writeBytes(bytes: ByteArray) = file.writeBytes(bytes)
                            override fun setFileLength(length: Long) {
                                RandomAccessFile(file, "rw").use { it.setLength(length) }
                            }
                        },
                    )
                } finally {
                    file.delete()
                }
            }
        },
    )

    @Test fun monoM4aRetainsItsDurationAndSignal() = shared.monoM4aRetainsItsDurationAndSignal()
    @Test fun stereoM4aCombinesBothChannelsAtHalfGain() = shared.stereoM4aCombinesBothChannelsAtHalfGain()
    @Test fun m4aHeaderIsRecognizedWithoutAFileExtension() = shared.m4aHeaderIsRecognizedWithoutAFileExtension()
    @Test fun exactlySixtySecondsOfM4aIsAccepted() = shared.exactlySixtySecondsOfM4aIsAccepted()
    @Test fun m4aLongerThanSixtySecondsIsRejected() = shared.m4aLongerThanSixtySecondsIsRejected()
    @Test fun unsupportedM4aEncodingExplainsSupportedFormat() = shared.unsupportedM4aEncodingExplainsSupportedFormat()
    @Test fun truncatedM4aIsRejectedAndTheNextImportStillWorks() = shared.truncatedM4aIsRejectedAndTheNextImportStillWorks()
    @Test fun truncatedAudioPayloadIsRejectedInsteadOfImportingItsPrefix() = shared.truncatedAudioPayloadIsRejectedInsteadOfImportingItsPrefix()
    @Test fun m4aLargerThanFileLimitIsRejectedBeforeDecoding() = shared.m4aLargerThanFileLimitIsRejectedBeforeDecoding()
}
