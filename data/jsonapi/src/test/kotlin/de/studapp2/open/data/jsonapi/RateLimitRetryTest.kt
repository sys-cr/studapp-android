// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import de.studapp2.open.core.util.suspendCatching
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RateLimitRetryTest {

    private val vndApi = "application/vnd.api+json"
    private val base = "https://studip.example.org/jsonapi.php/v1"
    private val okBody = """{"data":{"id":"me","type":"users","attributes":{}}}"""

    /** Answers 429 for the first [throttled] requests, then 200. */
    private fun client(
        throttled: Int,
        retryAfter: String?,
        delays: MutableList<Long>,
        calls: IntArray,
    ): JsonApiClient {
        val engine = MockEngine {
            calls[0]++
            if (calls[0] <= throttled) {
                val headers = retryAfter?.let { headersOf(HttpHeaders.RetryAfter, it) } ?: headersOf()
                respond("", HttpStatusCode.TooManyRequests, headers)
            } else {
                respond(okBody, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, vndApi))
            }
        }
        val http = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        return JsonApiClient(
            base,
            tokenProvider = { "t" },
            httpClient = http,
            rateLimitRetry = RateLimitRetry(delay = { delays += it }),
        )
    }

    @Test
    fun `retries a 429 with exponential backoff`() = runTest {
        val delays = mutableListOf<Long>()
        val calls = intArrayOf(0)
        val id = client(throttled = 2, retryAfter = null, delays, calls).fetchOne("/users/me") { it.id }

        assertEquals("me", id)
        assertEquals(3, calls[0])
        assertEquals(listOf(2_000L, 4_000L), delays)
    }

    @Test
    fun `honours Retry-After in seconds`() = runTest {
        val delays = mutableListOf<Long>()
        val calls = intArrayOf(0)
        client(throttled = 1, retryAfter = "7", delays, calls).fetchOne("/users/me") { it.id }

        assertEquals(listOf(7_000L), delays)
    }

    @Test
    fun `gives up after three retries and surfaces the 429`() = runTest {
        val delays = mutableListOf<Long>()
        val calls = intArrayOf(0)
        val client = client(throttled = Int.MAX_VALUE, retryAfter = null, delays, calls)

        val error = suspendCatching { client.fetchOne("/users/me") { it.id } }.exceptionOrNull()

        assertTrue(error is JsonApiException, "expected a JsonApiException, got $error")
        error as JsonApiException

        assertEquals(429, error.httpStatus)
        assertEquals(4, calls[0])
        assertEquals(listOf(2_000L, 4_000L, 8_000L), delays)
    }

    @Test
    fun `caps an excessive Retry-After`() {
        val retry = RateLimitRetry(delay = {})
        assertEquals(60_000L, retry.delayFor(0, "86400"))
    }

    @Test
    fun `ignores a non-numeric Retry-After`() {
        val retry = RateLimitRetry(delay = {})
        assertEquals(4_000L, retry.delayFor(1, "Wed, 21 Oct 2026 07:28:00 GMT"))
    }
}
