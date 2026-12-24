// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.persistence.dao.EventDao
import de.studapp2.open.data.persistence.entity.EventEntity
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.IOException

/**
 * Locks down the event aggregation: lecture dates live in `courses/{id}/events`,
 * not the sparse global `users/{id}/events` feed, so a global-only sync left the
 * "Heute" widget and the timetable empty while iOS – aggregating both – populated.
 */
class EventAggregationTest {

    private val vndApi = "application/vnd.api+json"

    private fun eventsArray(type: String, vararg ids: String): String {
        val items = ids.joinToString(",") { id ->
            """{"id":"$id","type":"$type","attributes":{"title":"Event $id","start":1000,"end":2000}}"""
        }
        return """{"data":[$items],"links":{"next":null}}"""
    }

    private fun coursesArray(vararg ids: String): String {
        val items = ids.joinToString(",") { id ->
            """{"id":"$id","type":"courses","attributes":{"title":"Course $id"}}"""
        }
        return """{"data":[$items],"links":{"next":null}}"""
    }

    private val userEnvelope = """{"data":{"id":"u1","type":"users","attributes":{}}}"""

    private fun client(routes: Map<String, String>, failPaths: Set<String> = emptySet()): JsonApiClient {
        val engine = MockEngine { request ->
            val path = request.url.encodedPath
            when {
                path in failPaths -> respondError(HttpStatusCode.InternalServerError)
                routes.containsKey(path) -> respond(
                    content = routes.getValue(path),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, vndApi),
                )
                else -> respondError(HttpStatusCode.NotFound)
            }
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
        return JsonApiClient(baseUrl = "https://x.local", tokenProvider = { "token" }, httpClient = http)
    }

    @Test
    fun `aggregates per-course events the global feed misses`() = runTest {
        val dao = mockk<EventDao>(relaxed = true)
        val captured = slot<List<EventEntity>>()
        coEvery { dao.reconcile(any(), capture(captured)) } returns Unit
        val repo = EventRepositoryImpl(
            dao = dao,
            jsonApiClient = client(
                mapOf(
                    "/users/me" to userEnvelope,
                    "/users/u1/events" to eventsArray("events"), // global feed empty
                    "/users/u1/courses" to coursesArray("c1", "c2"),
                    "/courses/c1/events" to eventsArray("course-events", "e1"),
                    "/courses/c2/events" to eventsArray("course-events", "e2"),
                ),
            ),
        )

        repo.syncEvents("org")

        val byId = captured.captured.associateBy { it.id }
        assertEquals(setOf("e1", "e2"), byId.keys)
        assertEquals("c1", byId.getValue("e1").courseId)
        assertEquals("c2", byId.getValue("e2").courseId)
    }

    @Test
    fun `a single failing course does not tank the rest but deletes nothing`() = runTest {
        val dao = mockk<EventDao>(relaxed = true)
        val captured = slot<List<EventEntity>>()
        coEvery { dao.insertAll(capture(captured)) } returns Unit
        val repo = EventRepositoryImpl(
            dao = dao,
            jsonApiClient = client(
                routes = mapOf(
                    "/users/me" to userEnvelope,
                    "/users/u1/events" to eventsArray("events", "g1"),
                    "/users/u1/courses" to coursesArray("c1", "c2"),
                    "/courses/c1/events" to eventsArray("course-events", "e1"),
                ),
                failPaths = setOf("/courses/c2/events"),
            ),
        )

        assertThrows<IOException> { repo.syncEvents("org") }

        assertEquals(setOf("g1", "e1"), captured.captured.map { it.id }.toSet())
        // The fetch is incomplete, so the failed course's cached events must survive.
        coVerify(exactly = 0) { dao.reconcile(any(), any()) }
    }
}
