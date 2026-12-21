// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.AnnouncementEditError
import de.studapp2.open.core.domain.AnnouncementEditResult
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.persistence.dao.AnnouncementDao
import de.studapp2.open.data.persistence.entity.AnnouncementEntity
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Editing and deleting an announcement: what goes to Stud.IP and what the cache keeps. */
class AnnouncementEditTest {

    private val vndApi = "application/vnd.api+json"
    private val sentPatches = mutableListOf<JsonObject>()
    private val deletes = mutableListOf<String>()

    private val dao = mockk<AnnouncementDao>(relaxed = true) {
        coEvery { findById("n1", ORG) } returns AnnouncementEntity(
            id = "n1",
            title = "Alt",
            content = "Alter Text",
            mkdate = 100,
            expire = 200,
            authorId = "u1",
            courseId = "c1",
            orgId = ORG,
            isRead = true,
        )
    }

    private fun news(title: String, content: String, end: String) =
        """{"data":{"type":"news","id":"n1","attributes":{"title":"$title","content":"$content",
           "mkdate":"2026-10-01T10:00:00+02:00","publication-start":"$START","publication-end":"$end"},
           "relationships":{"author":{"data":{"type":"users","id":"u2"}}}}}"""

    private fun repo(
        get: Pair<HttpStatusCode, String> = HttpStatusCode.OK to news("Alt", "Alter Text", STORED_END),
        patch: Pair<HttpStatusCode, String> = HttpStatusCode.OK to news("Neu", "Neuer Text", UPDATED_END),
        delete: Pair<HttpStatusCode, String> = HttpStatusCode.NoContent to "",
    ): AnnouncementRepositoryImpl {
        val engine = MockEngine { request ->
            val (status, body) = when (request.method) {
                HttpMethod.Patch -> {
                    val text = (request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
                    sentPatches += Json.parseToJsonElement(text).jsonObject
                    patch
                }
                HttpMethod.Delete -> {
                    deletes += request.url.encodedPath
                    delete
                }
                else -> get
            }
            respond(body, status, headersOf(HttpHeaders.ContentType, vndApi))
        }
        val http = HttpClient(engine) { install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) } }
        val client = JsonApiClient("https://x.local", tokenProvider = { "t" }, httpClient = http)
        return AnnouncementRepositoryImpl(dao, client)
    }

    private fun sentAttributes() = sentPatches.single().getValue("data").jsonObject.getValue("attributes").jsonObject

    @Test
    fun `an edit keeps the publication start and sends the chosen end`() = runTest {
        val end = Instant.parse("2026-11-20T00:00:00Z")

        val result = repo().updateAnnouncement("n1", ORG, "Neu", "Neuer Text", end.epochSecond)

        assertEquals(AnnouncementEditResult.Done, result)
        val attributes = sentAttributes()
        assertEquals("Neu", attributes.getValue("title").jsonPrimitive.content)
        assertEquals("Neuer Text", attributes.getValue("content").jsonPrimitive.content)
        // Read back from the server, so a scheduled announcement is not published early.
        assertEquals(START, attributes.getValue("publication-start").jsonPrimitive.content)
        assertEquals("2026-11-20T00:00:00Z", attributes.getValue("publication-end").jsonPrimitive.content)
    }

    @Test
    fun `the cache takes the server's answer and keeps course and read state`() = runTest {
        val written = slot<List<AnnouncementEntity>>()
        coEvery { dao.insertAll(capture(written)) } returns Unit

        repo().updateAnnouncement("n1", ORG, "Neu", "Neuer Text", null)

        val row = written.captured.single()
        assertEquals("Neu", row.title)
        assertEquals("Neuer Text", row.content)
        assertEquals(Instant.parse("2026-11-21T00:00:00Z").epochSecond, row.expire)
        // Stud.IP records the editor as the author.
        assertEquals("u2", row.authorId)
        assertEquals("c1", row.courseId)
        assertTrue(row.isRead)
    }

    @Test
    fun `without an end date the edit gets the thirty day default`() = runTest {
        val before = Instant.now().plus(30, ChronoUnit.DAYS).minusSeconds(5)

        repo().updateAnnouncement("n1", ORG, "Neu", "Neuer Text", null)

        val end = Instant.parse(sentAttributes().getValue("publication-end").jsonPrimitive.content)
        assertTrue(end.isAfter(before) && end.isBefore(before.plusSeconds(60)), "$end")
    }

    @Test
    fun `an accepted edit without a readable answer updates the cached row with what was sent`() = runTest {
        val written = slot<List<AnnouncementEntity>>()
        coEvery { dao.insertAll(capture(written)) } returns Unit

        val result = repo(patch = HttpStatusCode.OK to "").updateAnnouncement("n1", ORG, "Neu", "Text", 300)

        assertEquals(AnnouncementEditResult.Done, result)
        val row = written.captured.single()
        assertEquals("Neu" to "Text", row.title to row.content)
        assertEquals(300L, row.expire)
        assertEquals("c1", row.courseId)
    }

    @Test
    fun `a refused edit is forbidden and leaves the cache alone`() = runTest {
        val result = repo(patch = HttpStatusCode.Forbidden to """{"errors":[{"status":"403"}]}""")
            .updateAnnouncement("n1", ORG, "Neu", "Text", null)

        assertEquals(AnnouncementEditResult.Failed(AnnouncementEditError.Forbidden), result)
        coVerify(exactly = 0) { dao.insertAll(any()) }
        coVerify(exactly = 0) { dao.deleteById(any(), any()) }
    }

    @Test
    fun `an edit of a removed announcement drops the local copy`() = runTest {
        val result = repo(get = HttpStatusCode.NotFound to """{"errors":[{"status":"404"}]}""")
            .updateAnnouncement("n1", ORG, "Neu", "Text", null)

        assertEquals(AnnouncementEditResult.Failed(AnnouncementEditError.NotFound), result)
        assertTrue(sentPatches.isEmpty())
        coVerify { dao.deleteById("n1", ORG) }
    }

    @Test
    fun `invalid dates are reported as rejected`() = runTest {
        val result = repo(patch = HttpStatusCode.UnprocessableEntity to """{"errors":[{"status":"422"}]}""")
            .updateAnnouncement("n1", ORG, "Neu", "Text", 1)

        assertEquals(AnnouncementEditResult.Failed(AnnouncementEditError.Rejected), result)
    }

    @Test
    fun `a server error is a network failure worth retrying`() = runTest {
        val result = repo(patch = HttpStatusCode.BadGateway to "<html>nginx</html>")
            .updateAnnouncement("n1", ORG, "Neu", "Text", null)

        assertEquals(AnnouncementEditResult.Failed(AnnouncementEditError.Network), result)
        coVerify(exactly = 0) { dao.insertAll(any()) }
    }

    @Test
    fun `a delete removes the announcement on the server and in the cache`() = runTest {
        val result = repo().deleteAnnouncement("n1", ORG)

        assertEquals(AnnouncementEditResult.Done, result)
        assertEquals(listOf("/news/n1"), deletes)
        coVerify { dao.deleteById("n1", ORG) }
    }

    @Test
    fun `a delete of an already removed announcement drops it too`() = runTest {
        val result = repo(delete = HttpStatusCode.NotFound to """{"errors":[{"status":"404"}]}""")
            .deleteAnnouncement("n1", ORG)

        assertEquals(AnnouncementEditResult.Failed(AnnouncementEditError.NotFound), result)
        coVerify { dao.deleteById("n1", ORG) }
    }

    @Test
    fun `a refused delete keeps the announcement`() = runTest {
        val result = repo(delete = HttpStatusCode.Forbidden to """{"errors":[{"status":"403"}]}""")
            .deleteAnnouncement("n1", ORG)

        assertEquals(AnnouncementEditResult.Failed(AnnouncementEditError.Forbidden), result)
        coVerify(exactly = 0) { dao.deleteById(any(), any()) }
    }

    private companion object {
        const val ORG = "org"
        const val START = "2026-10-22T00:00:00+02:00"
        const val STORED_END = "2026-11-06T01:00:00+01:00"
        const val UPDATED_END = "2026-11-21T01:00:00+01:00"
    }
}
