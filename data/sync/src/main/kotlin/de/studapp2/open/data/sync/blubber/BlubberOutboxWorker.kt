// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.sync.blubber

import de.studapp2.open.core.domain.blubber.BlubberChannelSyncEngine
import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberOutboxItem
import de.studapp2.open.core.domain.blubber.BlubberOutboxPolicy
import de.studapp2.open.core.domain.blubber.BlubberOutboxState
import de.studapp2.open.core.repository.BlubberCommentRepository
import de.studapp2.open.core.repository.BlubberOutboxRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.jsonapi.JsonApiException
import de.studapp2.open.data.jsonapi.holdingProblemNotices
import de.studapp2.open.data.jsonapi.withoutProblemNotices
import de.studapp2.open.data.persistence.blubberAuthors
import de.studapp2.open.data.persistence.toBlubberComment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Delivers queued messages: one at a time per channel, backing off on
 * transport and server errors, and keeping a final rejection on the message so
 * the user decides what happens to it.
 *
 * Because the API has no idempotency key, every retry first asks the server
 * whether the channel already carries the message – otherwise a lost response
 * would post it twice. Without an answer to that, the retry waits.
 *
 * @param beforeSave Enlists the caller with the signed-in session, so nothing
 *   is queued or sent while sign-out clears the data.
 */
class BlubberOutboxWorker(
    private val client: JsonApiClient,
    private val outboxRepository: BlubberOutboxRepository,
    private val commentRepository: BlubberCommentRepository,
    private val beforeSave: suspend () -> Unit = {},
    private val now: () -> Long = { System.currentTimeMillis() / MILLIS_PER_SECOND },
    private val jitter: () -> Double = { Math.random() },
) {

    /** Queues a message and returns the local item the timeline shows at once. */
    suspend fun enqueue(threadId: String, orgId: String, authorId: String, content: String): BlubberOutboxItem {
        val fresh = BlubberOutboxItem(
            id = UUID.randomUUID().toString(),
            orgId = orgId,
            threadId = threadId,
            authorId = authorId,
            content = content,
            createdAt = now(),
            state = BlubberOutboxState.Pending(now()),
        )
        // An identical message already in the channel is an earlier one, not
        // the server's copy of this one; remembered now, before a retry could
        // mistake it for that.
        val known = BlubberOutboxPolicy.knownAtEnqueue(fresh, commentRepository.all(threadId, orgId))
        val item = fresh.copy(knownCommentIds = known)
        beforeSave()
        outboxRepository.save(item)
        return item
    }

    /** Makes a rejected message due again; one that is on its way already stays so. */
    suspend fun retry(id: String, orgId: String) {
        val item = outboxRepository.all(orgId).firstOrNull { it.id == id } ?: return
        if (item.state == BlubberOutboxState.Sending) return
        outboxRepository.update(item.copy(state = BlubberOutboxState.Pending(now())))
    }

    /** Drops a message for good. */
    suspend fun discard(id: String, orgId: String) {
        outboxRepository.remove(id, orgId)
    }

    /** Sends what is due now and whatever falls due later, until the caller is cancelled. */
    suspend fun keepDraining(orgId: String) {
        while (true) {
            suspendCatching { drain(orgId) }
            delay(DRAIN_INTERVAL_MILLIS)
        }
    }

    /** Sends every due message of an institution; a second call while one runs returns at once. */
    suspend fun drain(orgId: String) {
        val started = drainingLock.withLock { draining.add(orgId) }
        if (!started) return
        try {
            beforeSave()
            if (!keepsOnlyOwn(orgId)) return
            BlubberOutboxPolicy.recoverInterrupted(outboxRepository.all(orgId), now()).forEach {
                outboxRepository.update(it)
            }
            while (true) {
                val next = BlubberOutboxPolicy.nextToSend(outboxRepository.all(orgId), now()) ?: return
                // Only a final rejection is worth a notice; anything else is sent again later.
                holdingProblemNotices(failed = { rejected -> rejected }) { deliver(next) }
            }
        } finally {
            // Also when cancelled: a mark left behind would stop the outbox until the app restarts.
            withContext(NonCancellable) { drainingLock.withLock { draining.remove(orgId) } }
        }
    }

    /**
     * Drops what somebody else queued on this device: it must never go out
     * under the name of the person signed in now. False when there is nothing
     * to send or nobody can say who is signed in.
     */
    private suspend fun keepsOnlyOwn(orgId: String): Boolean {
        val items = outboxRepository.all(orgId)
        if (items.isEmpty()) return false
        val me = withoutProblemNotices { client.currentUserId() } ?: return false
        items.filter { it.authorId.isNotEmpty() && it.authorId != me }.forEach { outboxRepository.remove(it.id, orgId) }
        return true
    }

    /** One attempt; true when the server rejected the message for good. */
    private suspend fun deliver(item: BlubberOutboxItem): Boolean {
        val stillQueued = outboxRepository.update(item.copy(state = BlubberOutboxState.Sending))
        if (!stillQueued) return false
        return try {
            if (item.attempt > 0 && adoptDuplicate(item)) return false
            val comment = post(item)
            if (comment != null) {
                commentRepository.upsertAll(listOf(comment))
                claim(item, comment.id)
            }
            outboxRepository.remove(item.id, item.orgId)
            false
        } catch (error: JsonApiException) {
            fail(item, error.httpStatus)
        } catch (error: CancellationException) {
            // Stays `Sending`; the next drain recovers it.
            throw error
        } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
            // No usable answer – offline, timeout, unreadable body. Retried
            // with backoff; a crash here would also strand the item in `Sending`.
            fail(item, null)
        }
    }

    /**
     * True when the channel already holds this message: an earlier attempt got
     * through and only its answer was lost. The queued copy is dropped and the
     * server's version takes its place.
     */
    private suspend fun adoptDuplicate(item: BlubberOutboxItem): Boolean {
        val inServerTime = item.copy(createdAt = item.createdAt + client.serverClockOffset())
        val duplicate = BlubberOutboxPolicy.duplicateOf(inServerTime, commentRepository.all(item.threadId, item.orgId))
            ?: BlubberOutboxPolicy.duplicateOf(inServerTime, sentSince(inServerTime))
            ?: return false
        claim(item, duplicate.id)
        outboxRepository.remove(item.id, item.orgId)
        commentRepository.upsertAll(listOf(duplicate))
        return true
    }

    /**
     * What the server's channel received since [item], timed by the server's
     * clock, was written. Unsorted, as
     * some servers refuse the sort field; all pages are read anyway.
     */
    private suspend fun sentSince(item: BlubberOutboxItem): List<BlubberComment> {
        val since = item.createdAt - BlubberOutboxPolicy.CLOCK_SKEW_SECONDS - BlubberChannelSyncEngine.OVERLAP_SECONDS
        val (primary, included) = client.fetchAllWithIncluded(
            path = "/blubber-threads/${item.threadId}/comments",
            pageSize = BlubberChannelSyncEngine.DELTA_LIMIT,
            extraParams = BLUBBER_COMMENT_FIELDS + ("filter[since]" to isoSeconds(since)),
        )
        val authors = blubberAuthors(included)
        return primary.mapNotNull { it.toBlubberComment(item.orgId, item.threadId, authors) }
    }

    /** Keeps later identical messages still queued from adopting [commentId] as theirs. */
    private suspend fun claim(item: BlubberOutboxItem, commentId: String) {
        BlubberOutboxPolicy.claim(item, commentId, outboxRepository.allInThread(item.threadId, item.orgId))
            .forEach { outboxRepository.update(it) }
    }

    private suspend fun post(item: BlubberOutboxItem): BlubberComment? = client.postForResource(
        path = "/blubber-threads/${item.threadId}/comments",
        payload = blubberCommentPayload(item.content),
    ) { resource -> resource.toBlubberComment(item.orgId, item.threadId) }

    /** Keeps the item for a later attempt or parks it; true when it is parked for good. */
    private suspend fun fail(item: BlubberOutboxItem, status: Int?): Boolean {
        val sending = item.copy(state = BlubberOutboxState.Sending)
        val after = BlubberOutboxPolicy.afterFailure(sending, status, now(), jitter())
        return outboxRepository.update(after) && after.state is BlubberOutboxState.Failed
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1_000L
        const val DRAIN_INTERVAL_MILLIS = 30_000L

        // Shared by every instance: Koin hands out the worker as a factory, and
        // two channel screens must not drain the same org's outbox in parallel.
        val draining = mutableSetOf<String>()
        val drainingLock = Mutex()
    }
}
