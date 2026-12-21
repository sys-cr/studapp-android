// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.blubber

import kotlinx.serialization.Serializable

/**
 * Persisted sync state of one channel.
 *
 * @property ranges Windows of history known to be complete.
 * @property historyExhausted True once a backfill reached the beginning of the channel.
 * @property pollCount Polls since the channel was opened; drives the window refresh.
 * @property sinceInstallAnchor Set in epoch seconds when the server rejected the
 *   newest-first sort: history is then unavailable and only messages after this
 *   anchor are ever fetched.
 */
@Serializable
data class BlubberChannelSyncState(
    val ranges: BlubberRangeSet = BlubberRangeSet(),
    val historyExhausted: Boolean = false,
    val pollCount: Int = 0,
    val sinceInstallAnchor: Long? = null,
)

/** What the caller wants to happen. */
sealed interface BlubberSyncTrigger {
    /** The channel view appears. */
    data object Open : BlubberSyncTrigger

    /** A poll tick while the channel is open. */
    data object Poll : BlubberSyncTrigger

    /** The user reached the oldest known message. */
    data object LoadOlder : BlubberSyncTrigger

    /**
     * The user asked for the history right before [before] (a gap row).
     *
     * @property before End of the gap in epoch seconds.
     */
    data class FillGap(val before: Long) : BlubberSyncTrigger
}

/** A request the caller has to perform against the JSON:API. */
sealed interface BlubberSyncRequest {
    /**
     * Newest window, newest-first – also the refresh.
     *
     * @property limit Page size to request.
     */
    data class Tail(val limit: Int) : BlubberSyncRequest

    /**
     * Everything created after [since], oldest first.
     *
     * @property since Lower bound in epoch seconds, exclusive on the server.
     * @property limit Page size to request.
     */
    data class Delta(val since: Long, val limit: Int) : BlubberSyncRequest

    /**
     * History right before [before], newest first.
     *
     * @property before Upper bound in epoch seconds, exclusive on the server.
     * @property limit Page size to request.
     */
    data class Backfill(val before: Long, val limit: Int) : BlubberSyncRequest
}

/**
 * The server's answer to a [BlubberSyncRequest].
 *
 * @property comments Decoded comments in any order.
 * @property requestedLimit The page size that was requested.
 * @property sortRejected True when the server refused the requested sort field.
 * @property receivedAt Time the response arrived, in epoch seconds.
 */
data class BlubberSyncResponse(
    val comments: List<BlubberComment>,
    val requestedLimit: Int,
    val sortRejected: Boolean = false,
    val receivedAt: Long,
)

/** Persistence effect produced by applying a response. */
sealed interface BlubberSyncEffect {
    /**
     * Insert or replace these comments.
     *
     * @property comments Comments to store.
     */
    data class Upsert(val comments: List<BlubberComment>) : BlubberSyncEffect

    /**
     * Remove comments the server no longer has.
     *
     * @property ids Ids to delete.
     */
    data class Delete(val ids: Set<String>) : BlubberSyncEffect
}

/**
 * The next request together with the state it was planned from.
 *
 * @property request What to ask the server for; null means nothing to do.
 * @property state State to persist, whether or not a request follows.
 */
data class BlubberSyncPlan(
    val request: BlubberSyncRequest?,
    val state: BlubberChannelSyncState,
)

/**
 * What a response changes.
 *
 * @property effects Persistence effects in the order they must be applied.
 * @property state State to persist afterwards.
 */
data class BlubberSyncApplication(
    val effects: List<BlubberSyncEffect>,
    val state: BlubberChannelSyncState,
)

/**
 * What the retention pass drops.
 *
 * @property deletedIds Comments to remove from the local store.
 * @property state State with the dropped history reopened as a gap.
 */
data class BlubberRetention(
    val deletedIds: Set<String>,
    val state: BlubberChannelSyncState,
)

/**
 * Planning and applying rules for one channel's history.
 *
 * Deliberately free of IO: it takes local state plus a server response and
 * returns the next request and the persistence effects. No database, no HTTP,
 * no UI – which is what makes it unit-testable and identical to the iOS build.
 *
 * Paging: the newest window comes from a newest-first page, new messages from
 * a strict `since` filter, older history from a strict `before` filter. Edits
 * and deletions are invisible to a forward delta, so the newest window is
 * re-fetched on open and on every fifth poll and diffed against what is known.
 *
 * Equal timestamps: several messages can share the second at
 * which a full page ends, and the server cuts among them in any order. That
 * boundary second is therefore never marked complete – the known window starts
 * one second later – so the next backfill (`before` = start of the known
 * window) asks for the whole boundary second again; the upsert is idempotent.
 * Paging can only move past a second that alone fills less than a page.
 */
object BlubberChannelSyncEngine {
    /** Size of the newest window and of one backfill page. */
    const val WINDOW_LIMIT = 50

    /** Page size of a forward delta. */
    const val DELTA_LIMIT = 200

    /** Every n-th poll re-fetches the newest window instead of a delta. */
    const val REFRESH_EVERY = 5

    /** Seconds a delta reaches back behind the newest known creation time. */
    const val OVERLAP_SECONDS = 1L

    /** Decides the next request for [trigger]. */
    fun plan(trigger: BlubberSyncTrigger, state: BlubberChannelSyncState): BlubberSyncPlan {
        val anchor = state.sinceInstallAnchor
        if (anchor != null) return planSinceInstall(trigger, anchor, state)
        return when (trigger) {
            BlubberSyncTrigger.Open -> BlubberSyncPlan(BlubberSyncRequest.Tail(WINDOW_LIMIT), state)
            BlubberSyncTrigger.Poll -> planPoll(state)
            BlubberSyncTrigger.LoadOlder -> planLoadOlder(state)
            is BlubberSyncTrigger.FillGap ->
                BlubberSyncPlan(BlubberSyncRequest.Backfill(trigger.before, WINDOW_LIMIT), state)
        }
    }

    private fun planPoll(state: BlubberChannelSyncState): BlubberSyncPlan {
        val polled = state.copy(pollCount = state.pollCount + 1)
        val newest = polled.ranges.newest
        if (newest == null || polled.pollCount % REFRESH_EVERY == 0) {
            return BlubberSyncPlan(BlubberSyncRequest.Tail(WINDOW_LIMIT), polled)
        }
        return BlubberSyncPlan(BlubberSyncRequest.Delta(newest - OVERLAP_SECONDS, DELTA_LIMIT), polled)
    }

    private fun planLoadOlder(state: BlubberChannelSyncState): BlubberSyncPlan {
        val oldest = state.ranges.oldest
        if (state.historyExhausted || oldest == null) return BlubberSyncPlan(null, state)
        return BlubberSyncPlan(BlubberSyncRequest.Backfill(oldest, WINDOW_LIMIT), state)
    }

    private fun planSinceInstall(
        trigger: BlubberSyncTrigger,
        anchor: Long,
        state: BlubberChannelSyncState,
    ): BlubberSyncPlan = when (trigger) {
        BlubberSyncTrigger.LoadOlder, is BlubberSyncTrigger.FillGap -> BlubberSyncPlan(null, state)
        BlubberSyncTrigger.Open -> BlubberSyncPlan(deltaFrom(anchor, state), state)
        BlubberSyncTrigger.Poll -> {
            val polled = state.copy(pollCount = state.pollCount + 1)
            BlubberSyncPlan(deltaFrom(anchor, polled), polled)
        }
    }

    private fun deltaFrom(anchor: Long, state: BlubberChannelSyncState): BlubberSyncRequest {
        val since = (state.ranges.newest ?: anchor) - OVERLAP_SECONDS
        return BlubberSyncRequest.Delta(since, DELTA_LIMIT)
    }

    /**
     * Folds a response into [state] and returns what to persist.
     *
     * [known] are the comments currently stored for the channel; the refresh
     * diff and the delta de-duplication read from it.
     */
    fun apply(
        request: BlubberSyncRequest,
        response: BlubberSyncResponse,
        known: List<BlubberComment>,
        state: BlubberChannelSyncState,
    ): BlubberSyncApplication {
        if (response.sortRejected) {
            return BlubberSyncApplication(
                effects = emptyList(),
                state = state.copy(sinceInstallAnchor = response.receivedAt, historyExhausted = true),
            )
        }
        val sorted = response.comments.sortedByTimeline()
        return when (request) {
            is BlubberSyncRequest.Tail -> applyTail(sorted, request.limit, known, state)
            is BlubberSyncRequest.Delta -> applyDelta(sorted, request.since, known, state)
            is BlubberSyncRequest.Backfill -> applyBackfill(sorted, request.before, request.limit, state)
        }
    }

    private fun applyTail(
        sorted: List<BlubberComment>,
        limit: Int,
        known: List<BlubberComment>,
        state: BlubberChannelSyncState,
    ): BlubberSyncApplication {
        val oldest = sorted.firstOrNull()
        val newest = sorted.lastOrNull()
        if (oldest == null || newest == null) return applyEmptyTail(known, state)
        val complete = sorted.size < limit
        val windowFrom = if (complete) Long.MIN_VALUE else oldest.mkdate
        val serverIds = sorted.mapTo(mutableSetOf()) { it.id }
        // Strictly after the boundary second: a known message there may simply
        // lie beyond the page end, it is not gone.
        val stale = known.filter { it.mkdate > windowFrom && it.id !in serverIds }
        val cleared = if (complete) {
            state.copy(historyExhausted = true, ranges = BlubberRangeSet())
        } else {
            state
        }
        val effects = mutableListOf<BlubberSyncEffect>(BlubberSyncEffect.Upsert(sorted))
        if (stale.isNotEmpty()) effects += BlubberSyncEffect.Delete(stale.mapTo(mutableSetOf()) { it.id })
        val window = if (complete) BlubberRange(oldest.mkdate, newest.mkdate) else fullPageWindow(sorted, newest.mkdate)
        return BlubberSyncApplication(
            effects = effects,
            state = cleared.copy(ranges = cleared.ranges.insert(window)),
        )
    }

    /**
     * The window a full newest-first page proves complete, up to [to]: its
     * oldest second may hold more messages beyond the page end, so the window
     * starts one second later. A page filled by a single second cannot be paged
     * past with a `before` filter; it is taken as complete so paging still
     * moves on (the API offers nothing better).
     */
    private fun fullPageWindow(sorted: List<BlubberComment>, to: Long): BlubberRange {
        val boundary = sorted.first().mkdate
        val singleSecond = sorted.last().mkdate == boundary
        return if (singleSecond) BlubberRange.of(boundary, to) else BlubberRange.of(boundary + 1, to)
    }

    /** An empty newest window means the channel is empty: drop what is stored. */
    private fun applyEmptyTail(
        known: List<BlubberComment>,
        state: BlubberChannelSyncState,
    ): BlubberSyncApplication = BlubberSyncApplication(
        effects = if (known.isEmpty()) {
            emptyList()
        } else {
            listOf(BlubberSyncEffect.Delete(known.mapTo(mutableSetOf()) { it.id }))
        },
        state = state.copy(historyExhausted = true, ranges = BlubberRangeSet()),
    )

    private fun applyDelta(
        sorted: List<BlubberComment>,
        since: Long,
        known: List<BlubberComment>,
        state: BlubberChannelSyncState,
    ): BlubberSyncApplication {
        val newest = sorted.lastOrNull() ?: return BlubberSyncApplication(emptyList(), state)
        val knownIds = known.mapTo(mutableSetOf()) { it.id }
        val fresh = sorted.filter { it.id !in knownIds }
        return BlubberSyncApplication(
            effects = if (fresh.isEmpty()) emptyList() else listOf(BlubberSyncEffect.Upsert(fresh)),
            state = state.copy(ranges = state.ranges.insert(BlubberRange(since, newest.mkdate))),
        )
    }

    private fun applyBackfill(
        sorted: List<BlubberComment>,
        before: Long,
        limit: Int,
        state: BlubberChannelSyncState,
    ): BlubberSyncApplication {
        val short = sorted.size < limit
        val exhausted = state.copy(historyExhausted = state.historyExhausted || short)
        val oldest = sorted.firstOrNull() ?: return BlubberSyncApplication(emptyList(), exhausted)
        // A short page reached the channel start, its oldest second included.
        val window = if (short) BlubberRange.of(oldest.mkdate, before) else fullPageWindow(sorted, before)
        return BlubberSyncApplication(
            effects = listOf(BlubberSyncEffect.Upsert(sorted)),
            state = exhausted.copy(ranges = exhausted.ranges.insert(window)),
        )
    }

    /**
     * Applies the retention rule: keep the newest [keepNewest] comments plus
     * everything newer than [visitedAt]. The dropped history reads as a gap
     * again, so the channel can load it back on demand.
     */
    fun retain(
        comments: List<BlubberComment>,
        visitedAt: Long?,
        state: BlubberChannelSyncState,
        keepNewest: Int = WINDOW_LIMIT,
    ): BlubberRetention {
        val sorted = comments.sortedByTimeline()
        val keep = sorted.takeLast(keepNewest).mapTo(mutableSetOf()) { it.id }
        if (visitedAt != null) keep += sorted.filter { it.mkdate > visitedAt }.map { it.id }
        val oldestKept = sorted.firstOrNull { it.id in keep }
        // Keep the oldest kept second whole: the window below is trimmed to that
        // second and would otherwise claim messages that were just dropped.
        if (oldestKept != null) keep += sorted.filter { it.mkdate == oldestKept.mkdate }.map { it.id }
        val toDelete = sorted.mapTo(mutableSetOf()) { it.id } - keep
        if (toDelete.isEmpty() || oldestKept == null) return BlubberRetention(emptySet(), state)
        return BlubberRetention(
            deletedIds = toDelete,
            state = state.copy(
                ranges = state.ranges.trimOlderThan(oldestKept.mkdate),
                historyExhausted = false,
            ),
        )
    }

    /** Number of comments by other people newer than the local read marker. */
    fun unreadCount(
        comments: List<BlubberComment>,
        visitedAt: Long?,
        currentUserId: String,
    ): Int = comments.count { comment ->
        comment.authorId != currentUserId && (visitedAt == null || comment.mkdate > visitedAt)
    }
}
