// SPDX-License-Identifier: GPL-3.0-only
package com.quixotic7.remotefm1

import com.quixotic7.remotefm1.util.runCatchingCancellable
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class CoroutineSafetyTest {

    @Test
    fun runCatchingCancellable_returnsSuccessAndFailureForExceptions() {
        val ok = runCatchingCancellable { 42 }
        assertEquals(42, ok.getOrNull())

        val bad = runCatchingCancellable<Int> { throw IllegalStateException("boom") }
        assertTrue(bad.isFailure)
        assertTrue(bad.exceptionOrNull() is IllegalStateException)
    }

    @Test
    fun runCatchingCancellable_rethrowsCancellationAndError() {
        try {
            runCatchingCancellable<Unit> { throw CancellationException("cancelled") }
            fail("Expected CancellationException to propagate")
        } catch (_: CancellationException) {
            // expected
        }

        try {
            runCatchingCancellable<Unit> { throw AssertionError("fatal") }
            fail("Expected Error to propagate")
        } catch (_: AssertionError) {
            // expected
        }
    }

    @Test
    fun manifest_hasConfigChangesAndNoDuplicateSyxFilter() {
        val manifest = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
        ).firstOrNull { it.isFile }?.readText()
            ?: error("AndroidManifest.xml not found")

        assertTrue(manifest.contains("android:configChanges="))
        assertTrue(manifest.contains("orientation"))
        assertTrue(manifest.contains("screenSize"))
        assertTrue(manifest.contains("keyboard"))

        val syxFilterCount = Regex("""<data android:pathPattern="\.\*\\\\\.syx" />""")
            .findAll(manifest).count()
        assertEquals("Duplicate .syx intent-filter detected", 1, syxFilterCount)
    }
}
