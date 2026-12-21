// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.persistence.dao.AnnouncementDao
import de.studapp2.open.data.persistence.entity.AnnouncementEntity
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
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

/**
 * Locks down the announcement aggregation: the app pulls the global
 * `users/{id}/news` feed (often near-empty) and the course-bound
 * `courses/{id}/news`, as iOS does; the global feed alone would leave the
 * Ankündigungen surfaces with 0 items where iOS shows dozens.
 */
class AnnouncementAggregationTest {

    private val vndApi = "application/vnd.api+json"

    private fun newsArray(vararg ids: String): String {
        val items = ids.joinToString(",") { id ->
            """{"id":"$id","type":"news","attributes":{"title":"Title $id","content":"Body $id"}}"""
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

    /** Builds a JsonApiClient whose mock engine routes by path; missing routes 404. */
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

    private fun captureReconcile(dao: AnnouncementDao): io.mockk.CapturingSlot<List<AnnouncementEntity>> {
        val captured = slot<List<AnnouncementEntity>>()
        coEvery { dao.reconcile(any(), capture(captured)) } returns Unit
        return captured
    }

    @Test
    fun `aggregates course-bound news the global feed misses`() = runTest {
        val dao = mockk<AnnouncementDao>(relaxed = true)
        val captured = captureReconcile(dao)
        val repo = AnnouncementRepositoryImpl(
            dao = dao,
            jsonApiClient = client(
                mapOf(
                    "/users/me" to userEnvelope,
                    "/users/u1/news" to newsArray(), // global feed empty
                    "/users/u1/courses" to coursesArray("c1", "c2"),
                    "/courses/c1/news" to newsArray("n1"),
                    "/courses/c2/news" to newsArray("n2"),
                ),
            ),
        )

        repo.syncAnnouncements("org")

        val byId = captured.captured.associateBy { it.id }
        assertEquals(setOf("n1", "n2"), byId.keys)
        // Course id is stamped from the path even though the news resource omits
        // the relationship – this is what makes the per-course tab work.
        assertEquals("c1", byId.getValue("n1").courseId)
        assertEquals("c2", byId.getValue("n2").courseId)
    }

    @Test
    fun `aggregates system-wide start-page news from studip news`() = runTest {
        val dao = mockk<AnnouncementDao>(relaxed = true)
        val captured = captureReconcile(dao)
        val repo = AnnouncementRepositoryImpl(
            dao = dao,
            jsonApiClient = client(
                mapOf(
                    "/users/me" to userEnvelope,
                    "/users/u1/news" to newsArray("g1"), // personal feed (old)
                    "/studip/news" to newsArray("sys1"), // current institution-wide notice
                    "/users/u1/courses" to coursesArray("c1"),
                    "/courses/c1/news" to newsArray("n1"),
                ),
            ),
        )

        repo.syncAnnouncements("org")

        // The system-wide item is present and, coming from studip/news, carries
        // no course context.
        val byId = captured.captured.associateBy { it.id }
        assertEquals(setOf("g1", "sys1", "n1"), byId.keys)
        assertEquals(null, byId.getValue("sys1").courseId)
    }

    @Test
    fun `a missing studip news route does not tank the rest`() = runTest {
        val dao = mockk<AnnouncementDao>(relaxed = true)
        val captured = captureReconcile(dao)
        val repo = AnnouncementRepositoryImpl(
            dao = dao,
            jsonApiClient = client(
                routes = mapOf(
                    "/users/me" to userEnvelope,
                    "/users/u1/news" to newsArray("g1"),
                    "/users/u1/courses" to coursesArray("c1"),
                    "/courses/c1/news" to newsArray("n1"),
                ),
                // /studip/news is absent → mock engine 404s it.
            ),
        )

        repo.syncAnnouncements("org")

        assertEquals(setOf("g1", "n1"), captured.captured.map { it.id }.toSet())
    }

    @Test
    fun `a single failing course does not tank the rest but deletes nothing`() = runTest {
        val dao = mockk<AnnouncementDao>(relaxed = true)
        val captured = slot<List<AnnouncementEntity>>()
        coEvery { dao.upsertPreservingRead(any(), capture(captured)) } returns Unit
        val repo = AnnouncementRepositoryImpl(
            dao = dao,
            jsonApiClient = client(
                routes = mapOf(
                    "/users/me" to userEnvelope,
                    "/users/u1/news" to newsArray("g1"), // global feed has one
                    "/users/u1/courses" to coursesArray("c1", "c2"),
                    "/courses/c1/news" to newsArray("n1"),
                ),
                failPaths = setOf("/courses/c2/news"), // c2 errors out
            ),
        )

        repo.syncAnnouncements("org")

        assertEquals(setOf("g1", "n1"), captured.captured.map { it.id }.toSet())
        // The fetch is incomplete, so the failed course's cached news must survive.
        coVerify(exactly = 0) { dao.reconcile(any(), any()) }
        coVerify(exactly = 1) { dao.upsertPreservingRead("org", any()) }
    }

    @Test
    fun `aborts without reconciling when the user id cannot be resolved`() = runTest {
        val dao = mockk<AnnouncementDao>(relaxed = true)
        val repo = AnnouncementRepositoryImpl(
            dao = dao,
            jsonApiClient = client(routes = emptyMap()), // /users/me → 404
        )

        repo.syncAnnouncements("org")

        coVerify(exactly = 0) { dao.reconcile(any(), any()) }
    }

    @Test
    fun `marking several read writes only those ids, in chunks, once each`() = runTest {
        val dao = mockk<AnnouncementDao>(relaxed = true)
        val repo = AnnouncementRepositoryImpl(dao = dao, jsonApiClient = client(routes = emptyMap()))
        val ids = (1..1_001).map { "n$it" }

        repo.markRead(ids + "n1", "org")

        coVerify(exactly = 1) { dao.markReadBulk("org", ids.subList(0, 500)) }
        coVerify(exactly = 1) { dao.markReadBulk("org", ids.subList(500, 1_000)) }
        coVerify(exactly = 1) { dao.markReadBulk("org", listOf("n1001")) }
    }

    @Test
    fun `marking no ids read writes nothing`() = runTest {
        val dao = mockk<AnnouncementDao>(relaxed = true)
        val repo = AnnouncementRepositoryImpl(dao = dao, jsonApiClient = client(routes = emptyMap()))

        repo.markRead(emptyList(), "org")

        coVerify(exactly = 0) { dao.markReadBulk(any(), any()) }
    }
}
