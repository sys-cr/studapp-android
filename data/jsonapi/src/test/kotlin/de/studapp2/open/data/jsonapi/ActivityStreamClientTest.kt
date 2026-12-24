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
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ActivityStreamClientTest {

    private val base = "https://studip.example.org/jsonapi.php/v1"
    private val vnd = "application/vnd.api+json"

    private val me = """{"data":{"id":"u1","type":"users","attributes":{}}}"""

    private val stream = """
    {"data":[
      {"id":"a1","type":"activities",
       "attributes":{"title":"Neue Ankündigung","content":"Klausurtermin steht","verb":"created","activity-type":"news","mkdate":"2026-06-11T10:00:00+00:00"},
       "relationships":{"context":{"data":{"type":"courses","id":"c-9"}}}},
      {"id":"a2","type":"activities",
       "attributes":{"title":"Neue Datei","content":"Skript.pdf","verb":"created","activity-type":"documents","mkdate":"2026-06-11T09:00:00+00:00"},
       "relationships":{"context":{"data":{"type":"courses","id":"c-9"}}}}
    ]}
    """.trimIndent()

    private fun client(
        handler: (path: String, query: String) -> Pair<
            HttpStatusCode,
            String,
            >,
    ): Pair<ActivityStreamClient, () -> String> {
        var lastStreamQuery = ""
        val engine = MockEngine { request ->
            val path = request.url.encodedPath
            if (path.endsWith("/activitystream")) lastStreamQuery = request.url.encodedQuery
            val (status, body) = handler(path, request.url.encodedQuery)
            respond(body, status, headersOf(HttpHeaders.ContentType, vnd))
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
        val c = ActivityStreamClient(JsonApiClient(base, tokenProvider = { "t" }, httpClient = http))
        return c to { lastStreamQuery }
    }

    @Test
    fun `parses activities with course context and epoch mkdate`() = runTest {
        val (c, query) = client { path, _ ->
            when {
                path.endsWith("/users/me") -> HttpStatusCode.OK to me
                path.endsWith("/activitystream") -> HttpStatusCode.OK to stream
                else -> HttpStatusCode.NotFound to ""
            }
        }
        val acts = c.newSince(sinceEpochSeconds = 1_781_000_000, nowEpochSeconds = 1_781_400_000)
        assertEquals(2, acts!!.size)
        assertEquals("a1", acts[0].id)
        assertEquals("c-9", acts[0].courseId)
        assertEquals("news", acts[0].activityType)
        assertEquals("Klausurtermin steht", acts[0].content)
        assertEquals(
            java.time.OffsetDateTime.parse("2026-06-11T10:00:00+00:00").toEpochSecond(),
            acts[0].mkdate,
        )
        assertTrue(
            query().contains("filter%5Bstart%5D=1781000000") || query().contains("filter[start]=1781000000"),
            "delta window must be sent: ${query()}",
        )
    }

    @Test
    fun `the user's own actions are left out and other people's carry their actor`() = runTest {
        val withActors = """
        {"data":[
          {"id":"own","type":"activities","attributes":{"activity-type":"news","mkdate":"2026-06-11T10:00:00+00:00"},
           "relationships":{"actor":{"data":{"type":"users","id":"u1"}}}},
          {"id":"other","type":"activities","attributes":{"activity-type":"news","mkdate":"2026-06-11T10:00:00+00:00"},
           "relationships":{"actor":{"data":{"type":"users","id":"u2"}}}},
          {"id":"system","type":"activities","attributes":{"activity-type":"news","mkdate":"2026-06-11T10:00:00+00:00"}}
        ]}
        """.trimIndent()
        val (c, _) = client { path, _ ->
            when {
                path.endsWith("/users/me") -> HttpStatusCode.OK to me
                path.endsWith("/activitystream") -> HttpStatusCode.OK to withActors
                else -> HttpStatusCode.NotFound to ""
            }
        }

        val acts = c.newSince(0, 1).orEmpty()

        assertEquals(listOf("other", "system"), acts.map { it.id })
        assertEquals(listOf("u2", null), acts.map { it.actorId })
    }

    @Test
    fun `an answered request without activities is an empty list`() = runTest {
        val (c, _) = client { path, _ ->
            HttpStatusCode.OK to if (path.endsWith("/users/me")) me else """{"data":[]}"""
        }
        assertEquals(emptyList<Any>(), c.newSince(0, 1))
    }

    @Test
    fun `a request without a usable answer is told apart from nothing new`() = runTest {
        for (answer in listOf(
            HttpStatusCode.NotFound to "",
            HttpStatusCode.InternalServerError to "",
            HttpStatusCode.OK to "<html>",
            HttpStatusCode.OK to """{"meta":{}}""",
        )) {
            val (c, _) = client { path, _ -> if (path.endsWith("/users/me")) HttpStatusCode.OK to me else answer }
            assertNull(c.newSince(0, 1), "$answer")
        }
    }

    @Test
    fun `without a user id there is no answer`() = runTest {
        val (c, _) = client { _, _ -> HttpStatusCode.NotFound to "" }
        assertNull(c.newSince(0, 1))
    }
}
