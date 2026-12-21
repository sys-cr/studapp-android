// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode

/**
 * Retries a request the server answered with HTTP 429, backing off
 * exponentially between attempts.
 *
 * A `Retry-After` header given in seconds replaces the computed delay, capped at
 * [maxDelayMillis] so a hostile or misconfigured server cannot park a sync for
 * hours. The last 429 is returned to the caller unchanged, which surfaces it as
 * a normal error.
 *
 * @param maxRetries Retries after the first attempt.
 * @param baseDelayMillis Delay before the first retry; doubles for every further one.
 * @param delay Injected so tests do not wait in real time.
 */
class RateLimitRetry(
    private val maxRetries: Int = 3,
    private val baseDelayMillis: Long = 2_000,
    private val maxDelayMillis: Long = 60_000,
    private val delay: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
) {
    suspend fun run(send: suspend () -> HttpResponse): HttpResponse {
        var response = send()
        var retry = 0
        while (response.status == HttpStatusCode.TooManyRequests && retry < maxRetries) {
            delay(delayFor(retry, response.headers[HttpHeaders.RetryAfter]))
            retry++
            response = send()
        }
        return response
    }

    /**
     * For callers that stream the answer and cannot hand it to [run]: waits
     * before retry number [retry] (0-based) and returns true, or returns false
     * once the retries are spent.
     */
    suspend fun awaitRetry(retry: Int, retryAfter: String?): Boolean {
        if (retry >= maxRetries) return false
        delay(delayFor(retry, retryAfter))
        return true
    }

    /** Delay before retry number [retry] (0-based). */
    internal fun delayFor(retry: Int, retryAfter: String?): Long {
        val serverMillis = retryAfter?.trim()?.toLongOrNull()?.takeIf { it >= 0 }?.times(MILLIS_PER_SECOND)
        val backoff = baseDelayMillis shl retry
        return (serverMillis ?: backoff).coerceAtMost(maxDelayMillis)
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1_000L
    }
}
