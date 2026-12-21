// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.util.suspendCatching
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EnrolledCourseIdsCacheTest {

    private var now = 1_000L
    private val cache = EnrolledCourseIdsCache(ttlMillis = TTL, clock = { now })

    private class CountingFetch(private val ids: List<String>) {
        var calls = 0
        suspend fun load(): List<String> {
            calls++
            return ids
        }
    }

    @Test
    fun `serves the cached ids within the ttl and refetches after it`() = runTest {
        val fetch = CountingFetch(listOf("c1"))

        cache.get("org", "u1") { fetch.load() }
        now += TTL - 1
        assertEquals(listOf("c1"), cache.get("org", "u1") { fetch.load() })
        assertEquals(1, fetch.calls)

        now += 1
        cache.get("org", "u1") { fetch.load() }
        assertEquals(2, fetch.calls)
    }

    @Test
    fun `entries are isolated per organization and user`() = runTest {
        assertEquals(listOf("a"), cache.get("org-a", "u1") { listOf("a") })
        assertEquals(listOf("b"), cache.get("org-b", "u1") { listOf("b") })
        assertEquals(listOf("c"), cache.get("org-a", "u2") { listOf("c") })
        assertEquals(listOf("a"), cache.get("org-a", "u1") { listOf("unexpected") })
    }

    @Test
    fun `clear forces a refetch`() = runTest {
        val fetch = CountingFetch(listOf("c1"))
        cache.get("org", "u1") { fetch.load() }

        cache.clear()
        cache.get("org", "u1") { fetch.load() }

        assertEquals(2, fetch.calls)
    }

    @Test
    fun `a fetch running during clear does not repopulate the cache`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val stale = async {
            cache.get("org", "u1") {
                gate.await()
                listOf("old")
            }
        }
        runCurrent()

        cache.clear()
        gate.complete(Unit)
        stale.await()

        assertEquals(listOf("new"), cache.get("org", "u1") { listOf("new") })
    }

    @Test
    fun `concurrent callers share a single fetch`() = runTest {
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val fetch: suspend () -> List<String> = {
            calls++
            gate.await()
            listOf("c1")
        }

        val first = async { cache.get("org", "u1", fetch) }
        val second = async { cache.get("org", "u1", fetch) }
        runCurrent()
        gate.complete(Unit)

        assertEquals(listOf("c1"), first.await())
        assertEquals(listOf("c1"), second.await())
        assertEquals(1, calls)
    }

    @Test
    fun `failures are not cached`() = runTest {
        val failed = suspendCatching { cache.get("org", "u1") { error("offline") } }

        assertTrue(failed.isFailure)
        assertEquals(listOf("c1"), cache.get("org", "u1") { listOf("c1") })
    }

    private companion object {
        const val TTL = 60_000L
    }
}
