// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/**
 * Guards the pagination link resolution. Stud.IP returns `links.next` as a
 * **server-root-relative** path ("/jsonapi.php/v1/…"); appending it to the
 * full baseUrl (which already ends in "/jsonapi.php/v1") would produce a doubled
 * "/jsonapi.php/v1/jsonapi.php/v1/…" → 404, truncating every
 * multi-page list to its first 30 items.
 */
class PaginationLinkTest {

    private val vndApi = "application/vnd.api+json"
    private val base = "https://studip.example.org/jsonapi.php/v1"

    private fun page(id: String, next: String?): String {
        val nextJson = next?.let { "\"next\":\"$it\"" } ?: "\"next\":null"
        return """{"data":[{"id":"$id","type":"events","attributes":{}}],"links":{$nextJson}}"""
    }

    @Test
    fun `follows a server-root-relative next link without doubling the path`() = runTest {
        val seen = mutableListOf<String>()
        // Page 2 link is server-root-relative, exactly as Stud.IP sends it.
        val nextLink = "/jsonapi.php/v1/users/u/events?page%5Blimit%5D=30&page%5Boffset%5D=30"
        val engine = MockEngine { request ->
            seen += request.url.toString()
            val body = if (request.url.encodedQuery.contains("offset")) page("p2", null) else page("p1", nextLink)
            respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, vndApi))
        }
        val http = HttpClient(engine) {
            install(ContentNegotiation) {
                json(
                    Json {
                        ignoreUnknownKeys = true
                        isLenient = true
                    },
                )
            }
        }
        val client = JsonApiClient(base, tokenProvider = { "t" }, httpClient = http)

        val ids = client.paginate("/users/u/events") { it.id }.toList().flatten()

        // Both pages collected → the next link resolved to a real URL.
        assertEquals(listOf("p1", "p2"), ids)
        // The second request must hit the single, correct path – never doubled.
        val page2 = seen.first { it.contains("offset") }
        assertEquals(
            "https://studip.example.org/jsonapi.php/v1/users/u/events?page%5Blimit%5D=30&page%5Boffset%5D=30",
            page2,
        )
        assertFalse(page2.contains("jsonapi.php/v1/jsonapi.php"), "path was doubled: $page2")
    }

    private fun clientFor(engine: MockEngine): JsonApiClient {
        val http = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        return JsonApiClient(base, tokenProvider = { "t" }, httpClient = http)
    }

    @Test
    fun `a next link pointing to another host is not followed and makes the list incomplete`() = runTest {
        val seen = mutableListOf<String>()
        val engine = MockEngine { request ->
            seen += request.url.host
            respond(
                page("p1", "https://evil.example/jsonapi.php/v1/users/u/events?page%5Boffset%5D=30"),
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, vndApi),
            )
        }

        val client = clientFor(engine)

        assertThrows<IncompleteListException> { client.paginate("/users/u/events") { it.id }.toList() }
        assertThrows<IncompleteListException> { client.fetchAllWithIncluded("/users/u/events") }

        assertEquals(setOf("studip.example.org"), seen.toSet())
    }

    @Test
    fun `an answer without a data member is no empty list`() = runTest {
        for (body in listOf("{}", """{"meta":{"page":{"total":0}}}""", """{"data":null}""")) {
            val client = clientFor(
                MockEngine { respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, vndApi)) },
            )
            val reads: List<suspend () -> Any> = listOf(
                { client.paginate("/users/u/events") { it.id }.toList() },
                { client.fetchAllWithIncluded("/users/u/events") },
                { client.fetchList("/users/u/schedule") { it.id } },
                { client.fetchPageWithIncluded("/blubber-threads/t/comments", pageSize = 50) },
                { client.fetchListPage("/app-connect/user-events", emptyMap()) },
            )
            reads.forEach { read -> assertThrows<UnreadableResponseException> { read() } }
        }
    }

    @Test
    fun `follows an absolute next link to the same origin regardless of host case`() = runTest {
        val engine = MockEngine { request ->
            val body = if (request.url.encodedQuery.contains("offset")) {
                page("p2", null)
            } else {
                page("p1", "https://STUDIP.Example.org:443/jsonapi.php/v1/users/u/events?page%5Boffset%5D=30")
            }
            respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, vndApi))
        }

        val ids = clientFor(engine).paginate("/users/u/events") { it.id }.toList().flatten()

        assertEquals(listOf("p1", "p2"), ids)
    }

    @Test
    fun `a cyclic next link ends at the page cap with an error`() = runTest {
        var calls = 0
        val engine = MockEngine {
            calls++
            respond(
                page("p", "/jsonapi.php/v1/users/u/events?page%5Boffset%5D=30"),
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, vndApi),
            )
        }

        assertThrows<IncompleteListException> { clientFor(engine).paginate("/users/u/events") { it.id }.toList() }

        assertEquals(500, calls)
    }
}
