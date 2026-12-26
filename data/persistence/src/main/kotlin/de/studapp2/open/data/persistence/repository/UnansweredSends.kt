// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.jsonapi.JsonApiException
import de.studapp2.open.data.jsonapi.holdingProblemNotices
import de.studapp2.open.data.jsonapi.withoutProblemNotices
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap

/**
 * Sends texts to routes without an idempotency key. When an answer is lost, the
 * text may have arrived all the same: it is remembered, and goes out again
 * only after the server was asked and does not have it.
 *
 * @param T What makes two sends the same one: the text and whom it goes to.
 * @param serverTime The server's time in epoch seconds.
 */
internal class UnansweredSends<T : Any>(private val serverTime: () -> Long) {
    private val open = ConcurrentHashMap<T, Long>()

    /**
     * Sends [text] through [post]. [hasArrived] looks for it among what the
     * server received since the given time. True once the text is on the
     * server, false while nobody knows; a refusal or a connection that never
     * came about is thrown.
     */
    suspend fun send(text: T, hasArrived: suspend (since: Long) -> Boolean, post: suspend () -> Unit): Boolean =
        holdingProblemNotices {
            val since = open[text]
            when (if (since == null) false else look(text, since, hasArrived)) {
                true -> true
                false -> deliver(text, hasArrived, post)
                null -> false
            }
        }

    private suspend fun deliver(text: T, hasArrived: suspend (Long) -> Boolean, post: suspend () -> Unit): Boolean {
        val earlier = open[text]
        val since = earlier ?: (serverTime() - CLOCK_TOLERANCE_SECONDS)
        open[text] = since
        try {
            post()
        } catch (error: JsonApiException) {
            if (error.httpStatus >= SERVER_ERROR) return look(text, since, hasArrived) == true
            open.remove(text)
            throw error
        } catch (error: IOException) {
            if (error.neverReachedServer()) {
                // Only an earlier try can have arrived.
                if (earlier == null) open.remove(text)
                throw error
            }
            return look(text, since, hasArrived) == true
        }
        open.remove(text)
        return true
    }

    /** Whether [text] is on the server; null when the server does not tell. */
    private suspend fun look(text: T, since: Long, hasArrived: suspend (Long) -> Boolean): Boolean? {
        val arrived = suspendCatching { withoutProblemNotices { hasArrived(since) } }.getOrNull()
        if (arrived == true) open.remove(text)
        return arrived
    }

    private fun IOException.neverReachedServer(): Boolean =
        this is UnknownHostException || this is ConnectException || this is NoRouteToHostException

    private companion object {
        const val SERVER_ERROR = 500

        /** Both clocks count whole seconds, and the offset between them is measured on arrival of an answer. */
        const val CLOCK_TOLERANCE_SECONDS = 10L
    }
}

/** The server's time in epoch seconds, as far as an answer has told it. */
internal fun JsonApiClient.serverTime(): Long =
    System.currentTimeMillis() / MILLIS_PER_SECOND + (measuredClockOffset ?: 0L)

private const val MILLIS_PER_SECOND = 1_000L
