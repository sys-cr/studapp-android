// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.testing

import de.studapp2.open.data.jsonapi.JsonApiClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/**
 * Runs [block] for a method that promises never to throw (it reports failure in
 * its result instead) and fails the test if anything but cancellation escapes.
 */
@Suppress("TooGenericExceptionCaught") // Catching everything is the point of the check.
suspend fun <T> assertSurvives(fault: TransportFault, block: suspend () -> T): T = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    throw AssertionError("${e::class.qualifiedName} escaped under $fault – the caller would crash", e)
}

/**
 * Runs [block] for a method that may throw because every caller wraps it in
 * `suspendCatching`. That only catches [Exception], so an [Error] would still
 * crash; returns what was thrown, or null.
 */
@Suppress("TooGenericExceptionCaught") // Catching everything is the point of the check.
suspend fun thrownUnder(fault: TransportFault, block: suspend () -> Unit): Exception? = try {
    block()
    null
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    e
} catch (e: Throwable) {
    throw AssertionError("${e::class.qualifiedName} escaped under $fault – suspendCatching lets it through", e)
}

/**
 * Starts [block] against a server that never answers, cancels it once the first
 * request is underway, and fails if [block] swallowed the cancellation and
 * returned normally – a "Failed" result in place of cancellation keeps a
 * cancelled screen or sign-out writing after it was told to stop.
 */
suspend fun assertCancellationPropagates(block: suspend (JsonApiClient) -> Any?) = coroutineScope {
    val requestStarted = CompletableDeferred<Unit>()
    val engine = MockEngine { request ->
        if (request.url.encodedPath.endsWith("/users/me")) {
            respond(
                content = """{"data":{"id":"${FaultyServer.DEFAULT_USER_ID}","type":"users","attributes":{}}}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/vnd.api+json"),
            )
        } else {
            requestStarted.complete(Unit)
            awaitCancellation()
        }
    }
    val client = JsonApiClient(
        baseUrl = FAULTY_BASE_URL,
        tokenProvider = { "token" },
        httpClient = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        },
    )
    var returned = false
    val job = launch {
        block(client)
        returned = true
    }
    // Released by a block that never asks the server, too, instead of hanging.
    job.invokeOnCompletion { requestStarted.complete(Unit) }
    requestStarted.await()
    if (job.isCompleted) throw AssertionError("the call finished without a request to cancel")
    job.cancel()
    job.join()
    if (returned) throw AssertionError("the call swallowed its cancellation and returned normally")
}
