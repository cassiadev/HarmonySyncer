package com.cassiadev.harmonysyncer.audio

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.cassiadev.harmonysyncer.tests.MetronomeSettingsContract
import com.cassiadev.harmonysyncer.tests.MetronomeSettingsTestAdapter
import org.junit.Test

class MetronomeSettingsStoreDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferences = context.getSharedPreferences("metronome", Context.MODE_PRIVATE)
    private val shared = MetronomeSettingsContract(
        object : MetronomeSettingsTestAdapter {
            override fun clear() {
                preferences.edit().clear().commit()
            }

            override fun save(settings: MetronomeSettings) = MetronomeSettingsStore(context).save(settings)

            override fun load(): MetronomeSettings = MetronomeSettingsStore(context).load()

            override fun putRawInt(key: String, value: Int) {
                preferences.edit().putInt(key, value).commit()
            }

            override fun putRawBoolean(key: String, value: Boolean) {
                preferences.edit().putBoolean(key, value).commit()
            }

            override fun putRawString(key: String, value: String) {
                preferences.edit().putString(key, value).commit()
            }
        },
    )

    @Test fun savedSettingsLoadBack() = shared.savedSettingsLoadBack()
    @Test fun missingSettingsUseDefaults() = shared.missingSettingsUseDefaults()
    @Test fun invalidValuesFallBackPerKey() = shared.invalidValuesFallBackPerKey()
    @Test fun wrongTypeFallsBack() = shared.wrongTypeFallsBack()
}
