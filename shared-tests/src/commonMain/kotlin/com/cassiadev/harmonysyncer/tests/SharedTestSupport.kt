package com.cassiadev.harmonysyncer.tests

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import kotlin.math.abs
import kotlin.test.assertTrue

data class NamedTest(val name: String, val run: () -> Unit)

internal expect fun testMonotonicTimeNanos(): Long

@OptIn(ExperimentalTestApi::class)
internal expect fun runSharedComposeUiTest(block: ComposeUiTest.() -> Unit)

@OptIn(ExperimentalTestApi::class)
internal expect fun ComposeUiTest.dismissModalSheet()

internal fun assertDoubleEquals(expected: Double, actual: Double, absoluteTolerance: Double, message: String? = null) {
    val difference = abs(expected - actual)
    assertTrue(
        difference <= absoluteTolerance,
        buildString {
            if (message != null) append("$message: ")
            append("expected <$expected> (±$absoluteTolerance), actual <$actual> (diff $difference)")
        },
    )
}
