package com.cassiadev.harmonysyncer.tests

import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runAndroidComposeUiTest
import androidx.test.espresso.Espresso

internal actual fun testMonotonicTimeNanos(): Long = System.nanoTime()

@OptIn(ExperimentalTestApi::class)
internal actual fun runSharedComposeUiTest(block: ComposeUiTest.() -> Unit) {
    runAndroidComposeUiTest<ComponentActivity> {
        activity?.let { currentActivity ->
            runOnUiThread { currentActivity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }
        block()
    }
}

@OptIn(ExperimentalTestApi::class)
internal actual fun ComposeUiTest.dismissModalSheet() {
    Espresso.pressBack()
}
