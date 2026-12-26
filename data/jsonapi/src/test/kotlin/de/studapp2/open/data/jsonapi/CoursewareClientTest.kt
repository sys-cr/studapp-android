// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import de.studapp2.open.core.domain.courseware.CoursewareException
import de.studapp2.open.core.domain.courseware.CoursewareFailure
import de.studapp2.open.core.domain.courseware.CoursewareTreeAnswer
import de.studapp2.open.core.domain.courseware.CoursewareUnit
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.io.File

/** The Courseware reads against the answers recorded from Stud.IP 6.2. */
class CoursewareClientTest {

    private val base = "https://studip.example.org/jsonapi.php/v1"
    private val requests = mutableListOf<HttpRequestData>()
    private var refreshes = 0

    private fun courseware(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): CoursewareClient {
        val engine = MockEngine { request ->
            requests += request
            handler(request)
        }
        val api = JsonApiClient(
            base,
            tokenProvider = { "t" },
            onUnauthorized = { _ ->
                refreshes++
                "t2"
            },
            httpClient = HttpClient(engine),
            rateLimitRetry = RateLimitRetry(delay = {}),
        )
        return CoursewareClient(api)
    }

    private fun MockRequestHandleScope.json(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
        etag: String? = null,
    ): HttpResponseData {
        val type = HttpHeaders.ContentType to listOf("application/vnd.api+json")
        val headers = if (etag == null) headersOf(type) else headersOf(type, HttpHeaders.ETag to listOf(etag))
        return respond(body, status, headers)
    }

    private val unit = CoursewareUnit("1", 0, "1", "Grundlagen", null, false, true)

    @Test
    fun `units with the root page included`() = runTest {
        val client = courseware { json(fixture("units.json")) }

        val units = client.units("a07535cf2f8a72df33c12ddfa4b53dde")

        assertEquals(listOf("1", "2"), units.map { it.id })
        val url = requests.single().url
        assertEquals("/jsonapi.php/v1/courses/a07535cf2f8a72df33c12ddfa4b53dde/courseware-units", url.encodedPath)
        assertEquals("structural-element", url.parameters["include"])
        assertEquals("50", url.parameters["page[limit]"])
        assertEquals("Bearer t", requests.single().headers[HttpHeaders.Authorization])
    }

    @Test
    fun `the tree is asked with its etag and a 304 is not modified`() = runTest {
        val client = courseware { request ->
            if (request.headers[HttpHeaders.IfNoneMatch] == "W/\"a\"") {
                respond("", HttpStatusCode.NotModified)
            } else {
                json(fixture("descendants-unit1.json"), etag = "W/\"a\"")
            }
        }

        val first = client.tree(unit, null) as CoursewareTreeAnswer.Changed
        assertEquals(10, first.tree.order.size)
        assertEquals("W/\"a\"", first.etag)
        assertEquals(CoursewareTreeAnswer.NotModified, client.tree(unit, "W/\"a\""))
        assertEquals("/jsonapi.php/v1/courseware-structural-elements/1/descendants", requests[0].url.encodedPath)
        assertEquals("200", requests[0].url.parameters["page[limit]"])
        assertTrue(requests.none { it.url.encodedPath.endsWith("/children") })
    }

    @Test
    fun `paging follows next on the same origin only, and a paged tree carries no etag`() = runTest {
        val page1 = """{"data":[{"type":"courseware-structural-elements","id":"2","attributes":{"position":0},
            "relationships":{"parent":{"data":{"id":"1"}}}}],
            "links":{"next":"/jsonapi.php/v1/courseware-structural-elements/1/descendants?page%5Boffset%5D=200"}}"""
        val page2 = """{"data":[{"type":"courseware-structural-elements","id":"3","attributes":{"position":1},
            "relationships":{"parent":{"data":{"id":"1"}}}}],"links":{"next":"https://evil.example.com/steal"}}"""
        val client = courseware { request ->
            if (request.url.parameters["page[offset]"] == "200") json(page2) else json(page1, etag = "W/\"x\"")
        }

        val answer = client.tree(unit, null) as CoursewareTreeAnswer.Changed

        assertEquals(listOf("1", "2", "3"), answer.tree.order.map { it.id })
        assertTrue(answer.tree.truncated)
        assertNull(answer.etag)
        assertEquals(2, requests.size)
        assertTrue(requests.all { it.url.host == "studip.example.org" })
    }

    @Test
    fun `a unit list that goes on where the app cannot follow is refused, not cut`() = runTest {
        val page = """{"data":[],"links":{"next":"https://intern.example.com/courses/c/courseware-units"}}"""
        val client = courseware { json(page) }

        val error = assertThrows<CoursewareException> { client.units("a07535cf2f8a72df33c12ddfa4b53dde") }

        assertEquals(CoursewareFailure.Rejected, error.failure)
    }

    @Test
    fun `a page in one request`() = runTest {
        val client = courseware { json(fixture("element-2.json")) }

        val page = client.page("2")

        assertEquals(9, page.blocks.size)
        assertEquals("/jsonapi.php/v1/courseware-structural-elements/2", requests.single().url.encodedPath)
        assertEquals("containers,containers.blocks", requests.single().url.parameters["include"])
    }

    @ParameterizedTest
    @CsvSource("403,Forbidden", "404,NotFound", "500,Server", "503,Server", "429,Server", "400,Other")
    fun `error statuses map to failures`(status: Int, failure: CoursewareFailure) = runTest {
        val body = if (status == 403) fixture("element-6-403.json") else fixture("element-404.json")
        val client = courseware { json(body, HttpStatusCode.fromValue(status)) }

        val thrown = assertThrows<CoursewareException> { client.page("6") }
        assertEquals(failure, thrown.failure)
    }

    @Test
    fun `401 refreshes the token once and then gives up`() = runTest {
        val client = courseware { respond("", HttpStatusCode.Unauthorized) }

        val thrown = assertThrows<CoursewareException> { client.page("1") }

        assertEquals(CoursewareFailure.Unauthorized, thrown.failure)
        assertEquals(1, refreshes)
        assertEquals(listOf("Bearer t", "Bearer t2"), requests.map { it.headers[HttpHeaders.Authorization] })
    }

    @Test
    fun `401 then success after the refresh`() = runTest {
        val client = courseware { request ->
            if (request.headers[HttpHeaders.Authorization] == "Bearer t") {
                respond("", HttpStatusCode.Unauthorized)
            } else {
                json(fixture("element-1.json"))
            }
        }
        assertEquals("1", client.page("1").element.id)
    }

    @Test
    fun `a redirect to the login page counts as signed out`() = runTest {
        val client = courseware { request ->
            if (request.url.encodedPath.endsWith("/login")) {
                respond("<html>login</html>", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/html"))
            } else {
                respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://studip.example.org/login"))
            }
        }
        assertEquals(CoursewareFailure.Unauthorized, assertThrows<CoursewareException> { client.page("1") }.failure)
    }

    @Test
    fun `an HTML page, an unreadable body and an oversized answer are refused`() = runTest {
        val html = courseware {
            respond("<html>portal</html>", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/html"))
        }
        assertEquals(CoursewareFailure.Rejected, assertThrows<CoursewareException> { html.page("1") }.failure)
        val broken = courseware { json("{\"data\":") }
        assertEquals(CoursewareFailure.Rejected, assertThrows<CoursewareException> { broken.page("1") }.failure)
        val big = "{\"data\":{\"id\":\"1\",\"type\":\"x\",\"pad\":\"" + "x".repeat(6 * 1024 * 1024) + "\"}}"
        val huge = courseware { json(big) }
        assertEquals(CoursewareFailure.Rejected, assertThrows<CoursewareException> { huge.page("1") }.failure)
    }

    @Test
    fun `transport failures are offline`() = runTest {
        val client = courseware { throw java.io.IOException("down") }
        assertEquals(CoursewareFailure.Offline, assertThrows<CoursewareException> { client.page("1") }.failure)
    }

    @Test
    fun `unusable ids are refused without a request`() = runTest {
        val client = courseware { json("{}") }
        listOf("../users/me", "1/2", "1%2F2", "١").forEach { id ->
            assertEquals(CoursewareFailure.NotFound, assertThrows<CoursewareException> { client.page(id) }.failure)
        }
        assertThrows<CoursewareException> { client.file("../x") }
        assertThrows<CoursewareException> { client.units("a/b") }
        assertTrue(requests.isEmpty())
    }

    @Test
    fun `file metadata`() = runTest {
        val client = courseware { json(fixture("file-ref-pdf.json")) }

        val info = client.file("99690e62ae1330ff96cf7b220b07939f")

        assertEquals("skript.pdf", info.name)
        assertEquals("application/pdf", info.mimeType)
        assertEquals(632L, info.size)
        assertTrue(info.isDownloadable)
        assertTrue(info.changedAt > 0)
        assertEquals("/jsonapi.php/v1/file-refs/99690e62ae1330ff96cf7b220b07939f", requests.single().url.encodedPath)
    }

    @Test
    fun `a picture in a Courseware folder is downloadable`() = runTest {
        // Shape of FileRef in Stud.IP 6.x for a file of `Courseware\Filesystem\PublicFolder`
        // (the editor's upload folder of a Courseware): no `range` relationship, permissions present.
        val client = courseware {
            json(
                """{"data":{"type":"file-refs","id":"a605e05fe4ad18233b5dff033dd1128e","attributes":{
                   "name":"Aufbau_Courseware.png","description":null,"mkdate":"2026-10-22T00:01:06+02:00",
                   "chdate":"2026-10-22T00:01:06+02:00","downloads":3,"filesize":48211,"mime-type":"image/png",
                   "is-readable":true,"is-downloadable":true,"is-editable":false,"is-writable":false},
                   "relationships":{"parent":{"data":{"type":"folders","id":"0b8c4cf2b5e4b1a0f0e5bd7a9c3e1f2d"}},
                   "terms-of-use":{"data":{"type":"terms-of-use","id":"UNDEF_LICENSE"}}},
                   "meta":{"download-url":"sendfile.php?type=0&file_id=a605e05fe4ad18233b5dff033dd1128e"}}}""",
            )
        }

        val info = client.file("a605e05fe4ad18233b5dff033dd1128e")
        assertEquals("image/png", info.mimeType)
        assertEquals(48_211L, info.size)
        assertTrue(info.isDownloadable)
    }

    @Test
    fun `a file answer for another id is refused`() = runTest {
        val client = courseware { json(fixture("file-ref-image.json")) }
        assertEquals(
            CoursewareFailure.Rejected,
            assertThrows<CoursewareException> { client.file("99690e62ae1330ff96cf7b220b07939f") }.failure,
        )
    }

    @Test
    fun `routes of the discovery listing`() {
        val document = Json.parseToJsonElement(
            """{"data":[{"type":"slim-routes","id":"r1","attributes":{"methods":["GET"],
               "pattern":"/v1/courses/{id}/courseware-units"}},
               {"type":"slim-routes","id":"r2","attributes":{"methods":["GET","PATCH"],
               "pattern":"/v1/courseware-structural-elements/{id}"}}]}""",
        ).jsonObject
        assertEquals(
            setOf(
                "GET /courses/{id}/courseware-units",
                "GET /courseware-structural-elements/{id}",
                "PATCH /courseware-structural-elements/{id}",
            ),
            CoursewareClient.routesOf(document),
        )
    }

    private fun fixture(name: String): String {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "settings.gradle.kts").isFile }
        return File(root, "core/src/test/resources/contract/courseware/$name").readText()
    }
}
