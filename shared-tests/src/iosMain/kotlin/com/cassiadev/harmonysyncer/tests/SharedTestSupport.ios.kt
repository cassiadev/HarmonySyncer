package com.cassiadev.harmonysyncer.tests

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlinx.cinterop.ExperimentalForeignApi
import platform.posix.CLOCK_UPTIME_RAW
import platform.posix.clock_gettime_nsec_np

@OptIn(ExperimentalForeignApi::class)
internal actual fun testMonotonicTimeNanos(): Long =
    clock_gettime_nsec_np(CLOCK_UPTIME_RAW.toUInt()).toLong()

@OptIn(ExperimentalTestApi::class)
internal actual fun runSharedComposeUiTest(block: ComposeUiTest.() -> Unit) {
    runComposeUiTest { block() }
}

@OptIn(ExperimentalTestApi::class)
internal actual fun ComposeUiTest.dismissModalSheet() {
    val dismissable = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss), useUnmergedTree = true)
    if (dismissable.fetchSemanticsNodes().isNotEmpty()) {
        dismissable[0].performSemanticsAction(SemanticsActions.Dismiss)
    } else {
        onAllNodes(isDialog())[0].performTouchInput { click(Offset(centerX, 10f)) }
    }
    waitForIdle()
}
