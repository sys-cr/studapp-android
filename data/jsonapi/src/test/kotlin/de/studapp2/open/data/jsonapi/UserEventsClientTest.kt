// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/** The calendar route as the app-connect contract defines it. */
class UserEventsClientTest {

    private val base = "https://studip.example.org/jsonapi.php/v1"
    private val route = "app-connect/user-events"

    private fun client(
        answer: (offset: Int) -> Pair<HttpStatusCode, String>,
    ): Pair<UserEventsClient, List<HttpRequestData>> {
        val seen = mutableListOf<HttpRequestData>()
        val engine = MockEngine { request ->
            seen += request
            val offset = request.url.parameters["page[offset]"]?.toInt() ?: 0
            val (status, body) = answer(offset)
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/vnd.api+json"))
        }
        val http = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        val api = JsonApiClient(base, tokenProvider = { "t" }, httpClient = http)
        return UserEventsClient(api) to seen
    }

    private fun page(from: Int, count: Int, total: Int?): String {
        val items = (from until from + count).joinToString(",") { i ->
            """{"type":"course-events","id":"e$i","attributes":{"title":"T","start":"2026-11-02T10:15:00+01:00",""" +
                """"end":"2026-11-02T11:45:00+01:00","color":4},""" +
                """"relationships":{"owner":{"data":{"type":"courses","id":"c1"}}}}"""
        }
        val meta = total?.let { ""","meta":{"page":{"offset":$from,"limit":100,"total":$it}}""" }.orEmpty()
        return """{"data":[$items]$meta}"""
    }

    @Test
    fun `a window is read page by page until meta page total is reached`() = runTest {
        val (events, seen) = client { offset ->
            HttpStatusCode.OK to page(offset, minOf(100, 230 - offset), total = 230)
        }

        val entries = events.window(route, startEpochSeconds = 1_762_038_000)

        assertEquals(230, entries.size)
        assertEquals(listOf("0", "100", "200"), seen.map { it.url.parameters["page[offset]"] })
        seen.forEach { request ->
            assertEquals("/jsonapi.php/v1/app-connect/user-events", request.url.encodedPath)
            assertEquals("1762038000", request.url.parameters["filter[timestamp]"])
            assertEquals("100", request.url.parameters["page[limit]"])
        }
    }

    @Test
    fun `without a total a short page ends the window`() = runTest {
        val (events, seen) = client { offset ->
            HttpStatusCode.OK to page(offset, if (offset == 0) 100 else 7, total = null)
        }

        assertEquals(107, events.window(route, 0).size)
        assertEquals(2, seen.size)
    }

    @Test
    fun `an empty page before the total is an error, not a short window`() = runTest {
        val (events, seen) = client { offset ->
            HttpStatusCode.OK to page(offset, if (offset == 0) 3 else 0, total = 50)
        }

        assertThrows<IncompleteListException> { events.window(route, 0) }
        assertEquals(2, seen.size)
    }

    @Test
    fun `a window that never ends is an error, not a short window`() = runTest {
        val (events, _) = client { offset -> HttpStatusCode.OK to page(offset, 1, total = 1_000) }

        assertThrows<IncompleteListException> { events.window(route, 0) }
    }

    @Test
    fun `a switched-off route is thrown with its app-connect code`() = runTest {
        val (events, _) = client {
            HttpStatusCode.NotFound to """{"errors":[{"status":"404","code":"app-connect-feature-off"}]}"""
        }

        val error = assertThrows<JsonApiException> { events.window(route, 0) }

        assertEquals(404, error.httpStatus)
        assertEquals(AppConnectErrors.FEATURE_OFF, AppConnectErrors.code(error))
    }
}
