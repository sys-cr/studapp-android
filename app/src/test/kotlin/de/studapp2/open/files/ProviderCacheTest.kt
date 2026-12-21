// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.files

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException

/** Parallel and failed downloads of the system file browser. */
class ProviderCacheTest {

    @TempDir
    lateinit var dir: File

    @Test
    fun `two downloads of the same file never mix their bytes`() = runTest {
        val firstStarted = CompletableDeferred<Unit>()
        val secondDone = CompletableDeferred<Unit>()
        val first = async {
            downloadAtomically(dir, "f1") { out ->
                out.write("AAAA".toByteArray())
                firstStarted.complete(Unit)
                // The second download runs to completion in the middle of this one.
                secondDone.await()
                out.write("AAAA".toByteArray())
                true
            }
        }
        firstStarted.await()
        downloadAtomically(dir, "f1") { out ->
            out.write("BBBBBBBB".toByteArray())
            true
        }
        assertEquals("BBBBBBBB", File(dir, "f1").readText())
        secondDone.complete(Unit)
        first.await()

        assertEquals("AAAAAAAA", File(dir, "f1").readText())
        assertEquals(listOf("f1"), dir.list()!!.toList())
    }

    @Test
    fun `a failed download leaves neither a truncated file nor its temporary file`() = runTest {
        val result = downloadAtomically(dir, "f1") { out ->
            out.write("half".toByteArray())
            false
        }

        assertNull(result)
        assertTrue(dir.list()!!.isEmpty())
    }

    @Test
    fun `a broken connection keeps the previous complete copy`() = runTest {
        downloadAtomically(dir, "f1") { out ->
            out.write("complete".toByteArray())
            true
        }

        assertThrows<IOException> {
            downloadAtomically(dir, "f1") { out ->
                out.write("trunc".toByteArray())
                throw IOException("connection reset")
            }
        }

        assertEquals("complete", File(dir, "f1").readText())
        assertEquals(listOf("f1"), dir.list()!!.toList())
    }

    @Test
    fun `a folder is refreshed at most once per interval`() {
        var now = 0L
        val throttle = RefreshThrottle(minIntervalMillis = 60_000, now = { now })

        assertTrue(throttle.tryAcquire("folder"))
        assertFalse(throttle.tryAcquire("folder"))
        assertTrue(throttle.tryAcquire("other"))
        now = 60_000
        assertTrue(throttle.tryAcquire("folder"))
    }
}
