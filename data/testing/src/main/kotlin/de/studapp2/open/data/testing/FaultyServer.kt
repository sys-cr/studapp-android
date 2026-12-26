// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.testing

import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.jsonapi.RateLimitRetry
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import java.util.Collections

/** Base URL the fault clients talk to; `.test` is reserved and never resolves. */
const val FAULTY_BASE_URL = "https://studip.test/jsonapi.php/v1"

/**
 * A Stud.IP instance that answers every request with [fault] – except the ones
 * [healthy] lets through, by default `/users/me`, so a service gets past the
 * user-id lookup and actually reaches the route under test.
 *
 * [client] is a real [JsonApiClient] over a Ktor [MockEngine]: the fault goes
 * through the same status checks and body decoding as in production, so a test
 * sees exactly the exception type a caller would.
 *
 * @param userId Id `/users/me` resolves to.
 */
class FaultyServer(
    val fault: TransportFault,
    val userId: String = DEFAULT_USER_ID,
    private val healthy: (HttpRequestData) -> Boolean = { it.url.encodedPath.endsWith("/users/me") },
) {
    private val seen: MutableList<HttpRequestData> = Collections.synchronizedList(mutableListOf())
    private val waits: MutableList<Long> = Collections.synchronizedList(mutableListOf())

    /** Every request the server received, healthy ones included. */
    val requests: List<HttpRequestData> get() = seen.toList()

    /** How many requests got the fault. */
    val faulted: Int get() = seen.count { !healthy(it) }

    /**
     * Every back-off the client asked for after a 429. Recorded instead of
     * waited for, so a test never sleeps – and can assert the client caps a
     * hostile `Retry-After`.
     */
    val backoffMillis: List<Long> get() = waits.toList()

    val engine: MockEngine = MockEngine { request ->
        seen += request
        if (healthy(request)) respondUser() else respondFault(fault)
    }

    /**
     * A fresh client on this server. The 401 retry gets a "refreshed" token,
     * which the server rejects again – the realistic case of a revoked grant.
     */
    fun client(baseUrl: String = FAULTY_BASE_URL): JsonApiClient = JsonApiClient(
        baseUrl = baseUrl,
        tokenProvider = { "token" },
        onUnauthorized = { _ -> "refreshed-token" },
        httpClient = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        },
        rateLimitRetry = RateLimitRetry(delay = { waits += it }),
    )

    private fun MockRequestHandleScope.respondUser(): HttpResponseData = respond(
        content = """{"data":{"id":"$userId","type":"users","attributes":{"formatted-name":"Test"}}}""",
        status = HttpStatusCode.OK,
        headers = headersOf(HttpHeaders.ContentType, "application/vnd.api+json"),
    )

    companion object {
        const val DEFAULT_USER_ID = "u1"
    }
}

/** Answers with [fault] in a Ktor [MockEngine] handler; throws for a transport fault. */
fun MockRequestHandleScope.respondFault(fault: TransportFault): HttpResponseData {
    fault.exception()?.let { throw it }
    val status = checkNotNull(fault.status) { "$fault has neither an exception nor a status" }
    return respond(
        content = fault.body,
        status = HttpStatusCode.fromValue(status),
        headers = Headers.build {
            append(HttpHeaders.ContentType, fault.contentType)
            fault.headers.forEach { (name, value) -> append(name, value) }
        },
    )
}

/** A real [JsonApiClient] whose every request except `/users/me` fails with [fault]. */
fun faultyJsonApiClient(fault: TransportFault, userId: String = FaultyServer.DEFAULT_USER_ID): JsonApiClient =
    FaultyServer(fault, userId).client()
