// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.repository

import de.studapp2.open.core.domain.blubber.BlubberChannelSyncState
import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberOutboxItem
import de.studapp2.open.core.domain.blubber.BlubberThread
import kotlinx.coroutines.flow.Flow

/**
 * Channels of one institution plus the client-local per-channel state.
 *
 * Key of every row is `(id, orgId)` – tenant isolation is systemic, and the
 * wipe on logout covers every org-scoped table.
 */
interface BlubberThreadRepository {
    /** All channels of an institution, newest activity first; empty ones last. */
    fun observeThreads(orgId: String): Flow<List<BlubberThread>>

    /**
     * Inserts or updates channels from the server. The client-local read
     * marker and sync state of an existing row survive the update.
     */
    suspend fun upsertAll(threads: List<BlubberThread>)

    /**
     * Upserts [threads] and deletes every other channel of [orgId] – only
     * after a complete list fetch.
     */
    suspend fun reconcileAll(threads: List<BlubberThread>, orgId: String)

    /** Finds one channel. */
    suspend fun find(id: String, orgId: String): BlubberThread?

    /** All channels of an institution, newest activity first. */
    suspend fun all(orgId: String): List<BlubberThread>

    /**
     * The course channel of [courseId], if the server lists one – the basis
     * for the chat card in the course detail.
     */
    suspend fun threadForCourse(courseId: String, orgId: String): BlubberThread?

    /** Stores the newest message time the user has seen in the channel. */
    suspend fun setLocalVisitedAt(visitedAt: Long, id: String, orgId: String)

    /** The channel's sync state; null before the first sync. */
    suspend fun syncState(id: String, orgId: String): BlubberChannelSyncState?

    /** Persists the channel's sync state. */
    suspend fun setSyncState(state: BlubberChannelSyncState, id: String, orgId: String)

    /** Removes one channel, e.g. after the server denied access to it. */
    suspend fun delete(id: String, orgId: String)

    /** Tenant cleanup on logout, data deletion and widget removal. */
    suspend fun deleteAll(orgId: String)
}

/**
 * Messages, read in windows so a channel with a five-digit message count never
 * materialises as a whole.
 */
interface BlubberCommentRepository {
    /** Inserts or replaces comments. */
    suspend fun upsertAll(comments: List<BlubberComment>)

    /** Removes comments the server no longer has. */
    suspend fun delete(ids: Set<String>, orgId: String)

    /**
     * The newest [limit] comments older than [before] (strict), in timeline
     * order. A null [before] starts at the channel's end.
     */
    suspend fun window(threadId: String, orgId: String, before: Long?, limit: Int): List<BlubberComment>

    /**
     * Every stored comment of the channel in timeline order – for the sync
     * engine's refresh diff and the retention pass.
     */
    suspend fun all(threadId: String, orgId: String): List<BlubberComment>

    /** Number of stored comments in the channel. */
    suspend fun count(threadId: String, orgId: String): Int

    /** Removes the channel's comments. */
    suspend fun deleteAllInThread(threadId: String, orgId: String)

    /** Tenant cleanup. */
    suspend fun deleteAll(orgId: String)
}

/** Queued outgoing comments; they survive an app restart. */
interface BlubberOutboxRepository {
    /** Inserts or replaces an item. */
    suspend fun save(item: BlubberOutboxItem)

    /** Replaces an item still queued; false when it was removed meanwhile, which stays so. */
    suspend fun update(item: BlubberOutboxItem): Boolean

    /** Every queued item of an institution, oldest first. */
    suspend fun all(orgId: String): List<BlubberOutboxItem>

    /** Queued items of one channel, oldest first. */
    suspend fun allInThread(threadId: String, orgId: String): List<BlubberOutboxItem>

    /** Removes one item, e.g. after delivery. */
    suspend fun remove(id: String, orgId: String)

    /** Tenant cleanup. */
    suspend fun deleteAll(orgId: String)
}
