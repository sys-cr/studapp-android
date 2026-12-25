// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.sync.blubber

import de.studapp2.open.core.domain.blubber.BlubberChannelSyncEngine
import de.studapp2.open.core.domain.blubber.BlubberChannelSyncState
import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberSyncEffect
import de.studapp2.open.core.domain.blubber.BlubberSyncRequest
import de.studapp2.open.core.domain.blubber.BlubberSyncResponse
import de.studapp2.open.core.domain.blubber.BlubberSyncTrigger
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.core.repository.BlubberCommentRepository
import de.studapp2.open.core.repository.BlubberThreadRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.jsonapi.JsonApiException
import de.studapp2.open.data.jsonapi.withoutProblemNotices
import de.studapp2.open.data.persistence.blubberAuthors
import de.studapp2.open.data.persistence.toBlubberComment
import de.studapp2.open.data.persistence.toBlubberThread
import kotlinx.coroutines.CompletableDeferred
import java.io.IOException
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap

/** Result of one sync call. */
sealed interface BlubberSyncOutcome {
    /**
     * The server answered.
     *
     * @property fetched How many messages or channels came back.
     */
    data class Synced(val fetched: Int) : BlubberSyncOutcome

    /** The server denies the channel; it was removed from the local store. */
    data object Unavailable : BlubberSyncOutcome

    /**
     * Transport or server failure; the local store is untouched.
     *
     * @property status HTTP status, null when there was no answer at all.
     */
    data class Failed(val status: Int?) : BlubberSyncOutcome
}

/**
 * Drives the rules of [BlubberChannelSyncEngine] against the JSON:API and the
 * local store. Timers live with the callers – opening a channel, a poll tick,
 * coming back to the foreground all end up in [syncChannel] or [syncList] –
 * and identical calls that overlap are joined rather than sent twice.
 */
class BlubberSyncService(
    private val client: JsonApiClient,
    private val threadRepository: BlubberThreadRepository,
    private val commentRepository: BlubberCommentRepository,
    private val now: () -> Long = { System.currentTimeMillis() / MILLIS_PER_SECOND },
) {
    private val inFlight = ConcurrentHashMap<String, Run>()

    // MARK: channel

    /** Syncs one channel for [trigger]; an overlapping call for the same trigger joins the running one. */
    suspend fun syncChannel(
        threadId: String,
        orgId: String,
        trigger: BlubberSyncTrigger,
    ): BlubberSyncOutcome = coalesced("channel|$orgId|$threadId", trigger) {
        quietly(trigger is BlubberSyncTrigger.Poll) { runChannel(threadId, orgId, trigger) }
    }

    /** Marks the channel read up to its newest stored message. */
    suspend fun markVisited(threadId: String, orgId: String) {
        val newest = commentRepository.window(threadId, orgId, before = null, limit = 1).lastOrNull() ?: return
        threadRepository.setLocalVisitedAt(newest.mkdate, threadId, orgId)
    }

    /**
     * Messages by other people newer than the local read marker, leaving out
     * people in [hiddenAuthorIds]. Before the first visit the server's own count
     * stands in, because nothing is stored yet to count.
     */
    suspend fun unreadCount(
        threadId: String,
        orgId: String,
        currentUserId: String,
        hiddenAuthorIds: Set<String> = emptySet(),
    ): Int {
        val thread = threadRepository.find(threadId, orgId)
        val comments = commentRepository.all(threadId, orgId)
        val serverCount = thread?.serverUnseenCount
        if (thread?.localVisitedAt == null && comments.isEmpty() && serverCount != null) return serverCount
        val visible = comments.filter { it.authorId !in hiddenAuthorIds }
        return BlubberChannelSyncEngine.unreadCount(visible, thread?.localVisitedAt, currentUserId)
    }

    /** The newest stored message of the channel not written by someone in [hiddenAuthorIds]. */
    suspend fun newestVisibleComment(
        threadId: String,
        orgId: String,
        hiddenAuthorIds: Set<String> = emptySet(),
    ): BlubberComment? {
        val newest = commentRepository.window(threadId, orgId, before = null, limit = 1).lastOrNull()
        if (newest == null || newest.authorId !in hiddenAuthorIds) return newest
        return commentRepository.all(threadId, orgId).lastOrNull { it.authorId !in hiddenAuthorIds }
    }

    /**
     * Whether any stored channel holds unread messages by people not in
     * [hiddenAuthorIds]. Reads the local store only, without a request, so the home
     * tile can show a marker without the background polling the app
     * deliberately does not do.
     */
    suspend fun hasUnread(
        orgId: String,
        currentUserId: String,
        hiddenAuthorIds: Set<String> = emptySet(),
    ): Boolean = threadRepository.all(orgId).any {
        unreadCount(it.id, orgId, currentUserId, hiddenAuthorIds) > 0
    }

    /** Applies the retention rule after the channel view goes away. */
    suspend fun closeChannel(threadId: String, orgId: String) {
        val state = threadRepository.syncState(threadId, orgId) ?: return
        val comments = commentRepository.all(threadId, orgId)
        val visitedAt = threadRepository.find(threadId, orgId)?.localVisitedAt
        val retention = BlubberChannelSyncEngine.retain(comments, visitedAt, state)
        if (retention.deletedIds.isEmpty()) return
        commentRepository.delete(retention.deletedIds, orgId)
        threadRepository.setSyncState(retention.state, threadId, orgId)
    }

    private suspend fun runChannel(
        threadId: String,
        orgId: String,
        trigger: BlubberSyncTrigger,
    ): BlubberSyncOutcome {
        val stored = threadRepository.syncState(threadId, orgId) ?: BlubberChannelSyncState()
        val plan = BlubberChannelSyncEngine.plan(trigger, stored)
        val request = plan.request
        if (request == null) {
            threadRepository.setSyncState(plan.state, threadId, orgId)
            return BlubberSyncOutcome.Synced(0)
        }
        return try {
            val response = perform(request, threadId, orgId)
            persist(request, response, threadId, orgId, plan.state)
            BlubberSyncOutcome.Synced(response.comments.size)
        } catch (error: JsonApiException) {
            handleChannelError(error, request, threadId, orgId, plan.state)
        } catch (_: IOException) {
            // Offline or timeout: no answer, local store untouched.
            BlubberSyncOutcome.Failed(null)
        }
    }

    private suspend fun handleChannelError(
        error: JsonApiException,
        request: BlubberSyncRequest,
        threadId: String,
        orgId: String,
        state: BlubberChannelSyncState,
    ): BlubberSyncOutcome {
        if (isSortRejection(error)) {
            val rejection = BlubberSyncResponse(emptyList(), 0, sortRejected = true, receivedAt = now())
            persist(request, rejection, threadId, orgId, state)
            return BlubberSyncOutcome.Synced(0)
        }
        if (error.httpStatus == FORBIDDEN || error.httpStatus == NOT_FOUND) {
            commentRepository.deleteAllInThread(threadId, orgId)
            threadRepository.delete(threadId, orgId)
            return BlubberSyncOutcome.Unavailable
        }
        return BlubberSyncOutcome.Failed(error.httpStatus)
    }

    private suspend fun perform(
        request: BlubberSyncRequest,
        threadId: String,
        orgId: String,
    ): BlubberSyncResponse {
        val query = queryFor(request)
        val (primary, included) = client.fetchPageWithIncluded(
            path = "/blubber-threads/$threadId/comments",
            pageSize = query.limit,
            extraParams = query.params + BLUBBER_COMMENT_FIELDS,
        )
        val authors = blubberAuthors(included)
        val comments = primary.mapNotNull { it.toBlubberComment(orgId, threadId, authors) }
        return BlubberSyncResponse(comments, query.limit, receivedAt = now())
    }

    private suspend fun persist(
        request: BlubberSyncRequest,
        response: BlubberSyncResponse,
        threadId: String,
        orgId: String,
        state: BlubberChannelSyncState,
    ) {
        val known = commentRepository.all(threadId, orgId)
        val applied = BlubberChannelSyncEngine.apply(request, response, known, state)
        for (effect in applied.effects) {
            when (effect) {
                is BlubberSyncEffect.Upsert -> commentRepository.upsertAll(effect.comments)
                is BlubberSyncEffect.Delete -> commentRepository.delete(effect.ids, orgId)
            }
        }
        threadRepository.setSyncState(applied.state, threadId, orgId)
    }

    // MARK: list

    /**
     * Syncs the conversation list. A [full] run reconciles, so channels the
     * server no longer lists disappear; otherwise only channels with activity
     * since the newest known one are fetched.
     */
    suspend fun syncList(orgId: String, full: Boolean): BlubberSyncOutcome = coalesced("list|$orgId", full) {
        quietly(!full) { runList(orgId, full) }
    }

    private suspend fun runList(orgId: String, full: Boolean): BlubberSyncOutcome {
        val since = if (full) null else threadRepository.all(orgId).mapNotNull { it.latestActivity }.maxOrNull()
        val params = buildMap {
            putAll(THREAD_FIELDS)
            if (since != null) {
                put("filter[since]", isoSeconds(since - BlubberChannelSyncEngine.OVERLAP_SECONDS))
            }
        }
        return try {
            val (primary, _) = client.fetchAllWithIncluded("/blubber-threads", LIST_PAGE_SIZE, params)
            val threads = primary.mapNotNull { it.toBlubberThread(orgId) }
            if (since == null) {
                threadRepository.reconcileAll(threads, orgId)
            } else {
                threadRepository.upsertAll(threads)
            }
            BlubberSyncOutcome.Synced(threads.size)
        } catch (error: JsonApiException) {
            BlubberSyncOutcome.Failed(error.httpStatus)
        } catch (_: IOException) {
            BlubberSyncOutcome.Failed(null)
        }
    }

    // MARK: search

    /**
     * Channels matching [query] on the server. The hits are not stored: a
     * search is a view of the server's index, not a sync.
     */
    suspend fun searchThreads(orgId: String, query: String): List<BlubberThread> = suspendCatching {
        val (primary, _) = client.fetchAllWithIncluded(
            path = "/blubber-threads",
            pageSize = LIST_PAGE_SIZE,
            extraParams = THREAD_FIELDS + ("filter[search]" to query),
        )
        // Pages can overlap while channels move; keep each channel once.
        primary.mapNotNull { it.toBlubberThread(orgId) }.distinctBy { it.id }
    }.getOrDefault(emptyList())

    /** Messages of one channel matching [query], newest first. */
    suspend fun searchComments(
        threadId: String,
        orgId: String,
        query: String,
    ): List<BlubberComment> = suspendCatching {
        val (primary, included) = client.fetchPageWithIncluded(
            path = "/blubber-threads/$threadId/comments",
            pageSize = BlubberChannelSyncEngine.WINDOW_LIMIT,
            extraParams = BLUBBER_COMMENT_FIELDS + ("filter[search]" to query) + ("sort" to "-mkdate"),
        )
        val authors = blubberAuthors(included)
        primary.mapNotNull { it.toBlubberComment(orgId, threadId, authors) }
    }.getOrDefault(emptyList())

    // MARK: internals

    /** A poll tick backs off and comes back by itself, so its failures are not reported. */
    private suspend fun quietly(poll: Boolean, work: suspend () -> BlubberSyncOutcome): BlubberSyncOutcome =
        if (poll) withoutProblemNotices(work) else work()

    /**
     * Runs [work] unless the same [kind] of run is underway for [key], whose
     * outcome it then shares. Runs of another kind wait for each other: they
     * ask for something else, and both write the state of the same channel.
     */
    private suspend fun coalesced(
        key: String,
        kind: Any,
        work: suspend () -> BlubberSyncOutcome,
    ): BlubberSyncOutcome {
        val own = Run(kind)
        while (true) {
            val running = inFlight.putIfAbsent(key, own) ?: return lead(key, own, work)
            val shared = running.outcome.await()
            if (shared != null && running.kind == kind) return shared
        }
    }

    private suspend fun lead(key: String, run: Run, work: suspend () -> BlubberSyncOutcome): BlubberSyncOutcome {
        var outcome: BlubberSyncOutcome? = null
        try {
            return work().also { outcome = it }
        } catch (error: JsonApiException) {
            return BlubberSyncOutcome.Failed(error.httpStatus).also { outcome = it }
        } catch (_: IOException) {
            return BlubberSyncOutcome.Failed(null).also { outcome = it }
        } finally {
            // Whatever happens, the waiters must be released: one left waiting
            // would hang its caller – the poll loop among them – for good.
            inFlight.remove(key)
            run.outcome.complete(outcome)
        }
    }

    /**
     * One run in progress.
     *
     * @property kind What it asks for.
     * @property outcome Its result; null when it was cancelled or broke off, so
     *   that whoever waited runs on its own.
     */
    private class Run(val kind: Any) {
        val outcome = CompletableDeferred<BlubberSyncOutcome?>()
    }

    private data class ChannelQuery(val params: Map<String, String>, val limit: Int)

    private fun queryFor(request: BlubberSyncRequest): ChannelQuery = when (request) {
        is BlubberSyncRequest.Tail -> ChannelQuery(mapOf("sort" to "-mkdate"), request.limit)
        is BlubberSyncRequest.Delta -> ChannelQuery(
            mapOf("sort" to "mkdate", "filter[since]" to isoSeconds(request.since)),
            request.limit,
        )
        is BlubberSyncRequest.Backfill -> ChannelQuery(
            mapOf("sort" to "-mkdate", "filter[before]" to isoSeconds(request.before)),
            request.limit,
        )
    }

    /** Whether the server refused the requested sort field rather than the request. */
    private fun isSortRejection(error: JsonApiException): Boolean {
        if (error.httpStatus != BAD_REQUEST) return false
        val text = error.errors.joinToString(" ") { "${it.title.orEmpty()} ${it.detail.orEmpty()}" }
        return text.contains("sort", ignoreCase = true)
    }

    private companion object {
        const val LIST_PAGE_SIZE = 100
        const val MILLIS_PER_SECOND = 1_000L
        const val BAD_REQUEST = 400
        const val FORBIDDEN = 403
        const val NOT_FOUND = 404

        val THREAD_FIELDS = mapOf(
            "fields[blubber-threads]" to
                "name,context-type,content-html,is-commentable,is-writable,is-followed," +
                "latest-activity,mkdate,chdate,context,comments",
        )
    }
}

/** Sparse fieldsets keep a page of comments at about a tenth of its default size. */
internal val BLUBBER_COMMENT_FIELDS = mapOf(
    "include" to "author",
    "fields[blubber-comments]" to "content,content-html,is-writable,mkdate,chdate,author,thread",
    "fields[users]" to "formatted-name",
)

private val ISO_SECONDS: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX")

/** Epoch [seconds] as the time filters of the Blubber routes expect them. */
internal fun isoSeconds(seconds: Long): String = ISO_SECONDS.format(
    Instant.ofEpochSecond(seconds).atOffset(ZoneOffset.UTC),
)
