// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.blubber

import kotlinx.serialization.Serializable
import kotlin.math.min
import kotlin.math.pow

/** Delivery state of a queued comment. */
@Serializable
sealed interface BlubberOutboxState {
    /**
     * Waiting; eligible once [nextAttemptAt] has passed.
     *
     * @property nextAttemptAt Earliest next attempt in epoch seconds.
     */
    @Serializable
    data class Pending(val nextAttemptAt: Long) : BlubberOutboxState

    /** A request is in flight. */
    @Serializable
    data object Sending : BlubberOutboxState

    /**
     * The server rejected it for good; the user decides what happens next.
     *
     * @property status HTTP status of the final rejection, 0 when there was none.
     */
    @Serializable
    data class Failed(val status: Int) : BlubberOutboxState

    /**
     * Delivered.
     *
     * @property serverId Id the server assigned to the comment.
     */
    @Serializable
    data class Sent(val serverId: String) : BlubberOutboxState
}

/**
 * A queued outgoing comment. It lives in the outbox until the server confirms
 * it, and survives an app restart.
 *
 * @property id Local id; the server id replaces it after delivery.
 * @property orgId Organization the comment is sent to (tenant isolation).
 * @property threadId Target channel.
 * @property authorId The sending user.
 * @property content Raw text as typed.
 * @property createdAt Time the user hit send, in epoch seconds – the lower
 *   bound for the duplicate check.
 * @property attempt Delivery attempts so far.
 * @property state Current delivery state.
 * @property knownCommentIds Comments with the same text that already existed
 *   when this one was queued (or were delivered for an earlier queued copy):
 *   they are earlier messages, never the server's copy of this one.
 */
data class BlubberOutboxItem(
    val id: String,
    val orgId: String,
    val threadId: String,
    val authorId: String,
    val content: String,
    val createdAt: Long,
    val attempt: Int = 0,
    val state: BlubberOutboxState,
    val knownCommentIds: Set<String> = emptySet(),
)

/**
 * Scheduling and failure rules for the outbox: strictly serial per channel,
 * exponential backoff, final rejections stay on the message, and – because the
 * JSON:API has no idempotency key – a duplicate check against the channel
 * before every retry.
 */
object BlubberOutboxPolicy {
    /** Seconds before the first retry. */
    const val BASE_DELAY_SECONDS = 2.0

    /** Upper bound of the backoff in seconds. */
    const val MAX_DELAY_SECONDS = 300.0

    /**
     * How far a server timestamp may precede the local send time and still
     * count as the same message (device/server clock skew), in seconds.
     */
    const val CLOCK_SKEW_SECONDS = 60L

    /** Exponential backoff without jitter: 2 s, 4 s, 8 s … capped. */
    fun delaySeconds(attempt: Int): Double = min(MAX_DELAY_SECONDS, BASE_DELAY_SECONDS * 2.0.pow(maxOf(0, attempt - 1)))

    /** Backoff spread by ±20 %; [jitter] is a uniform value in `0..1`. */
    fun delaySeconds(attempt: Int, jitter: Double): Double {
        val spread = 0.8 + 0.4 * jitter.coerceIn(0.0, 1.0)
        return delaySeconds(attempt) * spread
    }

    /**
     * Whether a failure is worth another attempt. A null or non-positive
     * [status] means no HTTP answer at all (offline, timeout).
     */
    fun isRetryable(status: Int?): Boolean {
        if (status == null || status <= 0) return true
        return status == UNAUTHORIZED ||
            status == REQUEST_TIMEOUT ||
            status == TOO_MANY_REQUESTS ||
            status >= SERVER_ERROR
    }

    /** The item after a failed attempt: rescheduled, or parked as failed. */
    fun afterFailure(item: BlubberOutboxItem, status: Int?, now: Long, jitter: Double): BlubberOutboxItem {
        if (!isRetryable(status)) return item.copy(state = BlubberOutboxState.Failed(status ?: 0))
        val attempt = item.attempt + 1
        val wait = delaySeconds(attempt, jitter)
        return item.copy(
            attempt = attempt,
            state = BlubberOutboxState.Pending(now + wait.toLong()),
        )
    }

    /**
     * Items left in [BlubberOutboxState.Sending] by an interrupted delivery –
     * process killed, crash, coroutine cancelled – made due again. A drain only
     * starts when no other drain of the org runs, so any `Sending` item it finds
     * is stale; without this one of them would block its channel for good. The
     * attempt counter goes up so the next delivery first checks the channel for
     * the copy the server may already hold.
     */
    fun recoverInterrupted(items: List<BlubberOutboxItem>, now: Long): List<BlubberOutboxItem> = items
        .filter { it.state == BlubberOutboxState.Sending }
        .map { it.copy(attempt = it.attempt + 1, state = BlubberOutboxState.Pending(now)) }

    /** The oldest due item whose channel has nothing in flight. */
    fun nextToSend(items: List<BlubberOutboxItem>, now: Long): BlubberOutboxItem? {
        val busyThreads = items.filter { it.state == BlubberOutboxState.Sending }.mapTo(mutableSetOf()) { it.threadId }
        return items
            .filter { item ->
                val state = item.state
                state is BlubberOutboxState.Pending &&
                    state.nextAttemptAt <= now &&
                    item.threadId !in busyThreads
            }
            .minByOrNull { it.createdAt }
    }

    /**
     * A comment the server already holds for this item, if any: same author,
     * same text, created no earlier than the send time. Without this check a
     * retry after a lost response would post the message twice. The send time
     * of [item] has to be in server time, or a device clock that is ahead
     * hides the copy.
     *
     * Comments in [BlubberOutboxItem.knownCommentIds] never count: a second
     * "ok" sent within the clock-skew window would otherwise be taken for the
     * first one and silently dropped.
     */
    fun duplicateOf(item: BlubberOutboxItem, comments: List<BlubberComment>): BlubberComment? =
        comments.firstOrNull { it.id !in item.knownCommentIds && isSameMessage(item, it) }

    /**
     * The ids to remember when [item] is queued: the comments already in the
     * channel that the duplicate check would otherwise mistake for it. Times
     * play no part, as the device's clock may differ from the server's.
     */
    fun knownAtEnqueue(item: BlubberOutboxItem, comments: List<BlubberComment>): Set<String> =
        comments.filter { hasSameText(item, it) }.mapTo(mutableSetOf()) { it.id }

    /**
     * After [delivered] reached the server as [commentId], the later identical
     * items still queued in the same channel must not adopt that comment as
     * theirs. Returns those items with the id remembered; unaffected ones are
     * left out.
     */
    fun claim(
        delivered: BlubberOutboxItem,
        commentId: String,
        queued: List<BlubberOutboxItem>,
    ): List<BlubberOutboxItem> {
        val needle = normalise(delivered.content)
        return queued
            .filter {
                it.id != delivered.id &&
                    it.threadId == delivered.threadId &&
                    it.authorId == delivered.authorId &&
                    commentId !in it.knownCommentIds &&
                    normalise(it.content) == needle
            }
            .map { it.copy(knownCommentIds = it.knownCommentIds + commentId) }
    }

    private fun isSameMessage(item: BlubberOutboxItem, comment: BlubberComment): Boolean =
        comment.mkdate >= item.createdAt - CLOCK_SKEW_SECONDS && hasSameText(item, comment)

    private fun hasSameText(item: BlubberOutboxItem, comment: BlubberComment): Boolean {
        val needle = normalise(item.content)
        return comment.authorId == item.authorId &&
            (normalise(comment.contentRaw) == needle || normalise(comment.bodyPlain) == needle)
    }

    private fun normalise(text: String): String = text.split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")

    private const val UNAUTHORIZED = 401
    private const val REQUEST_TIMEOUT = 408
    private const val TOO_MANY_REQUESTS = 429
    private const val SERVER_ERROR = 500
}
