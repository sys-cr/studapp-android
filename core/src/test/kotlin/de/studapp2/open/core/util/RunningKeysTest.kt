// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.util

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class RunningKeysTest {
    private val keys = RunningKeys()

    @Test
    fun `the same key runs once at a time, another one beside it`() = runTest {
        val gate = CompletableDeferred<String>()
        val first = async { keys.runOnce("a") { gate.await() } }
        runCurrent()

        assertNull(keys.runOnce("a") { "second" })
        assertEquals("other", keys.runOnce("b") { "other" })
        gate.complete("first")

        assertEquals("first", first.await())
        assertEquals("again", keys.runOnce("a") { "again" })
    }

    @Test
    fun `a cancelled run frees its key`() = runTest {
        val job = launch { keys.runOnce("a") { awaitCancellation() } }
        runCurrent()
        job.cancel()
        runCurrent()

        assertEquals("again", keys.runOnce("a") { "again" })
    }
}
