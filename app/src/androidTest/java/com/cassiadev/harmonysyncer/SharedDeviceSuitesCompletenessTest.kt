package com.cassiadev.harmonysyncer

import com.cassiadev.harmonysyncer.audio.M4aImportDeviceTest
import com.cassiadev.harmonysyncer.audio.MetronomeSettingsStoreDeviceTest
import com.cassiadev.harmonysyncer.audio.MetronomeSettings
import com.cassiadev.harmonysyncer.tests.AudioPreviewScreenSuite
import com.cassiadev.harmonysyncer.tests.FixtureFile
import com.cassiadev.harmonysyncer.tests.M4aImportContract
import com.cassiadev.harmonysyncer.tests.M4aImportTestAdapter
import com.cassiadev.harmonysyncer.tests.MetronomeSettingsContract
import com.cassiadev.harmonysyncer.tests.MetronomeSettingsTestAdapter
import com.cassiadev.harmonysyncer.tests.NamedTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Guards against Android/iOS drift for device test delegators. */
class SharedDeviceSuitesCompletenessTest {
    @Test
    fun androidDeviceTestDelegatorsMatchSharedSuiteNames() {
        val pairs: List<Pair<Class<*>, List<NamedTest>>> = listOf(
            AudioPreviewScreenTest::class.java to AudioPreviewScreenSuite.tests,
            M4aImportDeviceTest::class.java to M4aImportContract(
                object : M4aImportTestAdapter {
                    override suspend fun withFixture(fixtureName: String, suffix: String, block: suspend (FixtureFile) -> Unit) = Unit
                },
            ).tests,
            MetronomeSettingsStoreDeviceTest::class.java to MetronomeSettingsContract(
                object : MetronomeSettingsTestAdapter {
                    override fun clear() = Unit
                    override fun save(settings: MetronomeSettings) = Unit
                    override fun load(): MetronomeSettings = MetronomeSettings()
                    override fun putRawInt(key: String, value: Int) = Unit
                    override fun putRawBoolean(key: String, value: Boolean) = Unit
                    override fun putRawString(key: String, value: String) = Unit
                },
            ).tests,
        )

        for ((androidTestClass, sharedTests) in pairs) {
            val androidNames = androidTestClass.declaredMethods
                .filter { it.isAnnotationPresent(Test::class.java) }
                .map { it.name }
                .toSet()
            assertEquals(
                "${androidTestClass.simpleName} drifted from its shared suite",
                sharedTests.map { it.name }.toSet(),
                androidNames,
            )
        }
    }
}
