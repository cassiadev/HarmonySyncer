package com.cassiadev.harmonysyncer.tests

import com.cassiadev.harmonysyncer.audio.MetronomeSettings
import kotlin.test.assertEquals

interface MetronomeSettingsTestAdapter {
    fun clear()
    fun save(settings: MetronomeSettings)
    fun load(): MetronomeSettings
    fun putRawInt(key: String, value: Int)
    fun putRawBoolean(key: String, value: Boolean)
    fun putRawString(key: String, value: String)
}

/** Shared persistence contract for Android SharedPreferences and iOS NSUserDefaults. */
class MetronomeSettingsContract(private val adapter: MetronomeSettingsTestAdapter) {
    val tests: List<NamedTest> = listOf(
        NamedTest("savedSettingsLoadBack", ::savedSettingsLoadBack),
        NamedTest("missingSettingsUseDefaults", ::missingSettingsUseDefaults),
        NamedTest("invalidValuesFallBackPerKey", ::invalidValuesFallBackPerKey),
        NamedTest("wrongTypeFallsBack", ::wrongTypeFallsBack),
    )

    fun savedSettingsLoadBack() = withCleanStore {
        val settings = MetronomeSettings(useForRecording = true, bpm = 97, beatsPerBar = 3, clickOn = false)
        adapter.save(settings)

        assertEquals(settings, adapter.load())
    }

    fun missingSettingsUseDefaults() = withCleanStore {
        assertEquals(MetronomeSettings(), adapter.load())
    }

    fun invalidValuesFallBackPerKey() = withCleanStore {
        adapter.putRawInt("bpm", 999)
        adapter.putRawInt("beatsPerBar", 5)
        adapter.putRawBoolean("clickOn", false)

        assertEquals(MetronomeSettings(clickOn = false), adapter.load())
    }

    fun wrongTypeFallsBack() = withCleanStore {
        adapter.putRawString("bpm", "fast")
        adapter.putRawInt("beatsPerBar", 3)

        assertEquals(MetronomeSettings(beatsPerBar = 3), adapter.load())
    }

    private fun withCleanStore(block: () -> Unit) {
        adapter.clear()
        try {
            block()
        } finally {
            adapter.clear()
        }
    }
}
