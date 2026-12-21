// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.mensa

import de.studapp2.open.core.domain.mensa.Canteen
import de.studapp2.open.core.domain.mensa.Meal
import de.studapp2.open.core.domain.mensa.MensaDataProvider
import de.studapp2.open.core.domain.mensa.MensaException
import de.studapp2.open.core.domain.mensa.MensaPlanDay
import de.studapp2.open.core.domain.mensa.OpenMensaDecoder
import de.studapp2.open.data.net.studAppHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate

/**
 * Ktor implementation of [MensaDataProvider] against the public OpenMensa API
 * v2. Rate-limit handling matches the iOS `OpenMensaClient`.
 *
 * Privacy: a bare JSON GET with only an `Accept` header – no auth token, no
 * location, nothing identifying. Decoding is delegated to the pure
 * [OpenMensaDecoder] in `:core`.
 *
 * Load on OpenMensa: at most [MAX_CONCURRENT_REQUESTS] requests of this client
 * are in flight at once, however many canteens and days the UI asks for. A
 * `429` is retried at most [MAX_RETRIES] times after the server's
 * `Retry-After` (capped at [MAX_BACKOFF_MS]), so a short burst limit costs a
 * moment, not an empty card.
 *
 * `204` and `404` mean "no plan" – a graceful empty state, never an error.
 */
class OpenMensaClient(
    private val baseUrl: String = "https://openmensa.org/api/v2",
    httpClient: HttpClient? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : MensaDataProvider {

    private val http: HttpClient = httpClient ?: studAppHttpClient()
    private val permits = Semaphore(MAX_CONCURRENT_REQUESTS)

    override suspend fun planDays(canteenId: Int, start: LocalDate, end: LocalDate): List<MensaPlanDay> =
        withContext(ioDispatcher) {
            val days = mutableListOf<MensaPlanDay>()
            var page = 1
            while (true) {
                val pageQuery = if (page == 1) "" else "&page=$page"
                val reply = get("$baseUrl/canteens/$canteenId/days?start=$start$pageQuery")
                val batch = reply.body?.let(OpenMensaDecoder::decodeDays).orEmpty()
                days += batch
                val reachedEnd = batch.isEmpty() || batch.maxOf { it.date } >= end
                if (reachedEnd || page >= (reply.totalPages ?: 1) || page >= MAX_PAGES) break
                page++
            }
            days.filter { it.date in start..end }.distinctBy { it.date }
        }

    override suspend fun meals(canteenId: Int, date: LocalDate): List<Meal> = withContext(ioDispatcher) {
        get("$baseUrl/canteens/$canteenId/days/$date/meals").body
            ?.let(OpenMensaDecoder::decodeMeals)
            .orEmpty()
    }

    override suspend fun canteen(canteenId: Int): Canteen = withContext(ioDispatcher) {
        val body = get("$baseUrl/canteens/$canteenId").body ?: throw MensaException.Malformed
        OpenMensaDecoder.decodeCanteen(body)
    }

    /** An answer: [body] null for "no plan" (204, 404); [totalPages] from `X-Total-Pages`. */
    private class Reply(val body: String?, val totalPages: Int?)

    /** GET with the 429 back-off; throws [MensaException] for every other failure. */
    private suspend fun get(url: String): Reply {
        var attempt = 0
        while (true) {
            val outcome = permits.withPermit { send(url) }
            when (outcome) {
                is Outcome.Done -> return outcome.reply
                is Outcome.RateLimited -> {
                    if (attempt >= MAX_RETRIES) throw MensaException.Http(HTTP_TOO_MANY_REQUESTS)
                    // Waits outside the permit, so a throttled request does not
                    // hold up the others.
                    delay(retryDelayMillis(outcome.retryAfter, attempt))
                    attempt++
                }
            }
        }
    }

    private sealed interface Outcome {
        class Done(val reply: Reply) : Outcome
        class RateLimited(val retryAfter: String?) : Outcome
    }

    /** One request, body read inside; transport failures surface as [MensaException.Transport]. */
    private suspend fun send(url: String): Outcome = try {
        val response = http.get(url) { header("Accept", "application/json") }
        when (val code = response.status.value) {
            HTTP_NO_CONTENT, HTTP_NOT_FOUND -> Outcome.Done(Reply(null, null))
            in HTTP_OK_RANGE -> Outcome.Done(
                Reply(response.bodyAsText(), response.headers[TOTAL_PAGES_HEADER]?.trim()?.toIntOrNull()),
            )
            HTTP_TOO_MANY_REQUESTS -> Outcome.RateLimited(response.headers[RETRY_AFTER_HEADER])
            else -> throw MensaException.Http(code)
        }
    } catch (e: IOException) {
        throw MensaException.Transport(e)
    }

    internal companion object {
        /** Requests of this client in flight at once (same as iOS). */
        const val MAX_CONCURRENT_REQUESTS = 3

        /** Retries after a 429 before the request fails. */
        const val MAX_RETRIES = 2

        /** Upper bound of one back-off, so a large `Retry-After` cannot stall the tile. */
        const val MAX_BACKOFF_MS = 3_000L

        /** Back-off of the first retry without a usable `Retry-After`; doubles per retry. */
        const val BASE_BACKOFF_MS = 500L

        /** Pages of the days list read at most; a page holds hundreds of days. */
        const val MAX_PAGES = 4

        private const val HTTP_NO_CONTENT = 204
        private const val HTTP_NOT_FOUND = 404
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private val HTTP_OK_RANGE = 200..299
        private const val TOTAL_PAGES_HEADER = "X-Total-Pages"
        private const val RETRY_AFTER_HEADER = "Retry-After"
        private const val MILLIS_PER_SECOND = 1_000

        /**
         * Back-off for a 429: the server's `Retry-After` in seconds when it is
         * a positive number, otherwise [BASE_BACKOFF_MS] doubled per attempt.
         * Always capped at [MAX_BACKOFF_MS].
         */
        fun retryDelayMillis(retryAfter: String?, attempt: Int): Long {
            val seconds = retryAfter?.trim()?.toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }
            val wanted = seconds?.let { (it * MILLIS_PER_SECOND).toLong() } ?: (BASE_BACKOFF_MS shl attempt)
            return wanted.coerceAtMost(MAX_BACKOFF_MS)
        }
    }
}
