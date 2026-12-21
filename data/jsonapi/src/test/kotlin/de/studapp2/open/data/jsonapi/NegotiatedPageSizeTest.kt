// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The client asks for a large page and settles for the documented one when the
 * instance refuses. The size belongs to the organisation, not to the route, so
 * one refusal has to reach every service sharing the client – and a route that
 * cannot carry the size even on a willing instance needs its own ceiling.
 */
class NegotiatedPageSizeTest {

    private val base = "https://hs.example/jsonapi.php/v1"

    private fun clientFor(engine: MockEngine) = JsonApiClient(
        base,
        tokenProvider = { "t" },
        httpClient = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        },
    )

    private fun error(status: Int, detail: String?) = JsonApiException(
        status,
        listOfNotNull(detail?.let { JsonApiErrorObject(detail = it) }),
    )

    @Test
    fun `asks for the large page before anything was refused`() {
        assertEquals(200, clientFor(MockEngine { respond("") }).pageSize())
    }

    @Test
    fun `a refused page size is lowered once and then stays put`() {
        val client = clientFor(MockEngine { respond("") })

        assertTrue(client.demotePageSize(error(400, "page limit exceeds maximum")))
        assertEquals(30, client.pageSize())
        assertFalse(client.demotePageSize(error(400, "page limit exceeds maximum")))
        assertEquals(30, client.pageSize())
    }

    @Test
    fun `a rejected delta filter does not cost the page size`() {
        val client = clientFor(MockEngine { respond("") })

        assertFalse(
            client.demotePageSize(error(400, "Filter parameter updated_since is not allowed.")),
            "the payload names the filter, so the page size is not the culprit",
        )
        assertEquals(200, client.pageSize())
    }

    @Test
    fun `token and route errors are not read as a page size refusal`() {
        val client = clientFor(MockEngine { respond("") })

        listOf(401, 403, 404).forEach { status ->
            assertFalse(client.demotePageSize(error(status, "no")), "status $status")
        }
        assertEquals(200, client.pageSize())
    }

    @Test
    fun `a server error counts as a refusal, because some instances answer 500`() {
        val client = clientFor(MockEngine { respond("") })

        assertTrue(client.demotePageSize(error(500, null)))
        assertEquals(30, client.pageSize())
    }

    @Test
    fun `the refused call is retried with the lowered size`() = runTest {
        val client = clientFor(MockEngine { respond("") })
        val asked = mutableListOf<Int>()

        val result = client.withNegotiatedPageSize { size ->
            asked += size
            if (size == 200) throw error(400, "page limit exceeds maximum")
            "ok"
        }

        assertEquals("ok", result)
        assertEquals(listOf(200, 30), asked)
    }

    @Test
    fun `both parallel branches get their retry, not just the one that lowered`() = runTest {
        val client = clientFor(MockEngine { respond("") })
        // Both branches must have read the size before either lowers it, so
        // they are held at a gate until both are inside.
        val gate = CompletableDeferred<Unit>()
        val arrived = CompletableDeferred<Unit>()
        val secondArrived = CompletableDeferred<Unit>()

        val sizes = coroutineScope {
            val a = async { branchSizes(client, gate, arrived) }
            val b = async { branchSizes(client, gate, secondArrived) }
            arrived.await()
            secondArrived.await()
            gate.complete(Unit)
            listOf(a.await(), b.await())
        }

        // Whoever loses the race is told `false` by demotePageSize; it must
        // still notice that the size moved and run again, or a whole mailbox
        // or file tree comes back empty depending on the scheduling.
        sizes.forEach { assertEquals(listOf(200, 30), it, "each branch retries at the lowered size") }
    }

    private suspend fun branchSizes(
        client: JsonApiClient,
        gate: CompletableDeferred<Unit>,
        arrived: CompletableDeferred<Unit>,
    ): List<Int> {
        val asked = mutableListOf<Int>()
        client.withNegotiatedPageSize { size ->
            asked += size
            if (size == 200) {
                arrived.complete(Unit)
                gate.await()
                throw error(400, "page limit exceeds maximum")
            }
        }
        return asked
    }

    @Test
    fun `a route at its own ceiling is not retried with a size it never asked for`() = runTest {
        val client = clientFor(MockEngine { respond("") })
        val asked = mutableListOf<Int>()

        val thrown = runCatching {
            client.withNegotiatedPageSize(cap = 30) { size ->
                asked += size
                throw error(500, null)
            }
        }.exceptionOrNull()

        assertTrue(thrown is JsonApiException, "the error reaches the caller")
        // One attempt at the capped size. The global size did drop, but for
        // this route nothing changed, so repeating it would be pointless.
        assertEquals(listOf(30), asked)
        assertEquals(30, client.pageSize())
    }

    @Test
    fun `the ceiling survives a lowered global size`() = runTest {
        val client = clientFor(MockEngine { respond("") })
        client.demotePageSize(error(400, "page limit exceeds maximum"))
        val asked = mutableListOf<Int>()

        client.withNegotiatedPageSize(cap = 100) { size -> asked += size }

        assertEquals(listOf(30), asked, "the lowered global size wins over a higher ceiling")
    }
}
