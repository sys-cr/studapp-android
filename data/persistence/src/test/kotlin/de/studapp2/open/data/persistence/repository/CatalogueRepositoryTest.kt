// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.data.jsonapi.JsonApiClient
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
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Locks down the two Stud.IP filter/pagination quirks that 400'd the whole
 * catalogue: `/courses` rejects `filter[search]` (wants `filter[q]`), and the
 * children of a `tree-node` reject `page[limit]`.
 */
class CatalogueRepositoryTest {

    private val vndApi = "application/vnd.api+json"

    private fun client(onRequest: (String) -> Unit, body: String): JsonApiClient =
        client(onRequest, bodies = { body })

    private fun client(onRequest: (String) -> Unit, bodies: () -> String): JsonApiClient {
        val engine = MockEngine { request ->
            onRequest(request.url.toString())
            respond(bodies(), HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, vndApi))
        }
        val http = HttpClient(engine) {
            install(ContentNegotiation) {
                json(
                    Json {
                        ignoreUnknownKeys = true
                        isLenient = true
                        coerceInputValues = true
                    },
                )
            }
        }
        return JsonApiClient("https://x.local", tokenProvider = { "t" }, httpClient = http)
    }

    @Test
    fun `search uses filter q and a 3-char minimum`() = runTest {
        val urls = mutableListOf<String>()
        val repo = CatalogueRepositoryImpl(client({ urls += it }, """{"data":[],"links":{"next":null}}"""))

        // Below the server minimum → no request at all.
        assertTrue(repo.searchCourses("Lo", "org", semesterId = null).isEmpty())
        assertTrue(urls.isEmpty())

        repo.searchCourses("Logik", "org", semesterId = "S1")
        val url = urls.single()
        assertTrue(url.contains("filter%5Bq%5D=Logik"), "must use filter[q]: $url")
        assertFalse(url.contains("filter%5Bsearch%5D"), "must NOT use filter[search]: $url")
        assertTrue(url.contains("filter%5Bsemester%5D=S1"), "must scope to filter[semester]: $url")
    }

    @Test
    fun `a course repeated on the next page is returned once`() = runTest {
        // Offset paging over a result set that shifts between two requests
        // repeats the row at the seam; the keyed result list crashes on it.
        val pages = listOf(
            """{"data":[${course("c1")},${course("c2")}],"links":{"next":"/courses?page[offset]=2"}}""",
            """{"data":[${course("c2")},${course("c3")}],"links":{"next":null}}""",
        )
        var served = 0
        val repo = CatalogueRepositoryImpl(client({ served++ }, bodies = { pages[served - 1] }))

        val found = repo.searchCourses("Logik", "org", semesterId = null)

        assertEquals(listOf("c1", "c2", "c3"), found.map { it.id })
    }

    @Test
    fun `the semesters of all pages are offered`() = runTest {
        // Stud.IP lists the oldest first, 30 a page: the current one comes last.
        val pages = listOf(
            """{"data":[${semester("old")}],"links":{"next":"/semesters?page[offset]=30"}}""",
            """{"data":[${semester("current")}],"links":{"next":null}}""",
        )
        var served = 0
        val repo = CatalogueRepositoryImpl(client({ served++ }, bodies = { pages[served - 1] }))

        assertEquals(listOf("old", "current"), repo.semesters("org").map { it.id })
    }

    private fun semester(id: String) =
        """{"type":"semesters","id":"$id","attributes":{"title":"$id","start":"2026-10-01T00:00:00+02:00",
            "end":"2027-03-31T23:59:59+02:00","visible":true}}"""

    private fun course(id: String) = """{"type":"courses","id":"$id","attributes":{"title":"Logik $id"}}"""

    @Test
    fun `tree-node children carry no page limit`() = runTest {
        val urls = mutableListOf<String>()
        val repo = CatalogueRepositoryImpl(client({ urls += it }, """{"data":[],"links":{"next":null}}"""))

        repo.childNodes(null, semesterId = null)
        // An empty children list short-circuits the prune pass, so the only request
        // is the children GET itself.
        val url = urls.single()
        assertTrue(url.contains("/tree-node/") && url.contains("/children"), url)
        assertFalse(url.contains("page"), "tree-node must not carry a page param: $url")
    }
}
