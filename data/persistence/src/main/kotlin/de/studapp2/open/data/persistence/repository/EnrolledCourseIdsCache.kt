// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Short-lived, in-memory cache of the enrolled course ids, keyed by organization
 * and user. The announcement and event aggregations both need the list and run
 * side by side during a bootstrap; sharing one instance turns their two requests
 * into one. Concurrent callers wait for the same fetch; failures are not cached.
 */
class EnrolledCourseIdsCache(
    private val ttlMillis: Long = DEFAULT_TTL_MILLIS,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private data class Entry(val ids: List<String>, val fetchedAt: Long)

    private val entries = ConcurrentHashMap<String, Entry>()
    private val mutex = Mutex()

    // Bumped by [clear] so a fetch that was already running cannot repopulate.
    private val generation = AtomicLong()

    suspend fun get(orgId: String, userId: String, fetch: suspend () -> List<String>): List<String> {
        val key = "$orgId/$userId"
        cached(key)?.let { return it }
        return mutex.withLock { cached(key) ?: load(key, fetch) }
    }

    /** Drops every entry; called when the session ends. */
    fun clear() {
        generation.incrementAndGet()
        entries.clear()
    }

    private fun cached(key: String): List<String>? {
        val entry = entries[key] ?: return null
        val age = clock() - entry.fetchedAt
        return if (age in 0 until ttlMillis) entry.ids else null
    }

    private suspend fun load(key: String, fetch: suspend () -> List<String>): List<String> {
        val startGeneration = generation.get()
        val ids = fetch()
        if (generation.get() == startGeneration) entries[key] = Entry(ids, clock())
        return ids
    }

    companion object {
        /** Long enough to cover one bootstrap run, short enough to pick up enrolment changes. */
        const val DEFAULT_TTL_MILLIS: Long = 60_000
    }
}
