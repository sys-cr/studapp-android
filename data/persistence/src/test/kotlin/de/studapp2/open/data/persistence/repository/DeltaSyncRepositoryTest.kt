// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.persistence.dao.AnnouncementDao
import de.studapp2.open.data.persistence.dao.EventDao
import de.studapp2.open.data.persistence.dao.MessageDao
import de.studapp2.open.data.persistence.sync.DeltaSyncRunner
import de.studapp2.open.data.persistence.sync.SyncResource
import de.studapp2.open.data.persistence.sync.SyncStamp
import de.studapp2.open.data.persistence.sync.SyncStampStore
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.Collections

/** Wires the repositories to [DeltaSyncRunner] and the shared course-id cache. */
class DeltaSyncRepositoryTest {

    private class MemoryStore : SyncStampStore {
        val stamps = mutableMapOf<Pair<String, SyncResource>, SyncStamp>()

        override suspend fun read(orgId: String, resource: SyncResource): SyncStamp? = stamps[orgId to resource]

        override suspend fun write(orgId: String, resource: SyncResource, stamp: SyncStamp) {
            stamps[orgId to resource] = stamp
        }
    }

    private val vndApi = "application/vnd.api+json"
    private val empty = """{"data":[],"links":{"next":null}}"""
    private val user = """{"data":{"id":"u1","type":"users","attributes":{}}}"""
    private val courses = """{"data":[{"id":"c1","type":"courses","attributes":{"title":"C"}}],"links":{"next":null}}"""
    private val filterRefusal =
        """{"errors":[{"status":"400","detail":"Filter parameter updated_since is not allowed."}]}"""

    /** Newest first, as the mailbox routes deliver, with a link to page two. */
    private val inboxPageOne = """
        {"data":[
          {"id":"m4","type":"messages","attributes":{"subject":"d","mkdate":400}},
          {"id":"m3","type":"messages","attributes":{"subject":"c","mkdate":300}}
        ],"links":{"next":"/users/u1/inbox?page%5Blimit%5D=30&page%5Boffset%5D=2"}}
    """.trimIndent()

    private val inboxPageTwo = """
        {"data":[
          {"id":"m2","type":"messages","attributes":{"subject":"b","mkdate":200}},
          {"id":"m1","type":"messages","attributes":{"subject":"a","mkdate":100}}
        ],"links":{"next":null}}
    """.trimIndent()

    private var now = 1_789_545_600_000L
    private val store = MemoryStore()
    private val runner = DeltaSyncRunner(store = store, clock = { now })
    private val requests: MutableList<HttpRequestData> = Collections.synchronizedList(mutableListOf())

    private fun client(
        handler: MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = { request ->
            val path = request.url.encodedPath
            val body = when {
                path == "/users/me" -> user
                path.endsWith("/courses") -> courses
                else -> empty
            }
            respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, vndApi))
        },
    ): JsonApiClient {
        val engine = MockEngine { request ->
            requests += request
            handler(this, request)
        }
        val http = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        return JsonApiClient("https://x.local", tokenProvider = { "t" }, httpClient = http)
    }

    private fun updatedSince(path: String): List<String?> = requests
        .filter { it.url.encodedPath == path }
        .map { it.url.parameters["filter[updated_since]"] }

    @Test
    fun `messages switch to a delta fetch after a full one`() = runTest {
        val dao = mockk<MessageDao>(relaxed = true)
        val repo = MessageRepositoryImpl(dao, client(), deltaSync = runner)

        repo.syncMessages("org")
        now += 60_000
        repo.syncMessages("org")

        assertEquals(listOf(null, "2026-09-16T08:00:00Z"), updatedSince("/users/u1/inbox"))
        assertEquals(listOf(null, "2026-09-16T08:00:00Z"), updatedSince("/users/u1/outbox"))
        coVerify(exactly = 1) { dao.reconcile("org", any()) }
        coVerify(exactly = 1) { dao.insertAll(any()) }
    }

    @Test
    fun `a refresh stops at the first mailbox page that holds nothing new`() = runTest {
        // Two pages, newest first, and a server that refuses the delta filter –
        // the Stud.IP mailbox situation. Without an early stop every refresh
        // would page the whole mailbox again.
        val http = client { request ->
            val path = request.url.encodedPath
            val offset = request.url.parameters["page[offset]"]
            when {
                path == "/users/me" -> respond(user, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, vndApi))
                request.url.parameters.contains("filter[updated_since]") ->
                    respond(filterRefusal, HttpStatusCode.BadRequest, headersOf(HttpHeaders.ContentType, vndApi))
                path.endsWith("/inbox") && offset == null ->
                    respond(inboxPageOne, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, vndApi))
                path.endsWith("/inbox") ->
                    respond(inboxPageTwo, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, vndApi))
                else -> respond(empty, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, vndApi))
            }
        }
        val dao = mockk<MessageDao>(relaxed = true)
        val repo = MessageRepositoryImpl(dao, http, deltaSync = runner)

        repo.syncMessages("org")
        assertEquals(1, secondPageRequestCount(), "the first run has no cache and pages everything")
        // Everything page one carries is now cached, so the next run may stop there.
        io.mockk.coEvery { dao.getAllIds("org") } returns listOf("m4", "m3")
        now += 60_000
        repo.syncMessages("org")

        assertEquals(
            1,
            secondPageRequestCount(),
            "the second run recognised page one and never asked for page two",
        )
        // Stopping early means the run did not see the whole mailbox: it must
        // not delete, and the weekly complete pass must stay due.
        coVerify(exactly = 1) { dao.reconcile("org", any()) }
        assertEquals(
            store.stamps.getValue("org" to SyncResource.MESSAGES).lastFullAt,
            now - 60_000,
            "the complete pass is still owed",
        )
    }

    @Test
    fun `a mailbox page with something new is followed to the end`() = runTest {
        val http = client { request ->
            val path = request.url.encodedPath
            val offset = request.url.parameters["page[offset]"]
            when {
                path == "/users/me" -> respond(user, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, vndApi))
                path.endsWith("/inbox") && offset == null ->
                    respond(inboxPageOne, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, vndApi))
                path.endsWith("/inbox") ->
                    respond(inboxPageTwo, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, vndApi))
                else -> respond(empty, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, vndApi))
            }
        }
        val dao = mockk<MessageDao>(relaxed = true)
        // "m4" is new, so page one cannot end the run.
        io.mockk.coEvery { dao.getAllIds("org") } returns listOf("m3")
        store.stamps["org" to SyncResource.MESSAGES] =
            SyncStamp(lastSuccessAt = now - 60_000, lastFullAt = now - 60_000)

        MessageRepositoryImpl(dao, http, deltaSync = runner).syncMessages("org")

        assertEquals(1, secondPageRequestCount(), "a page with news is followed to the end")
    }

    /** How often the mailbox's *second* page was fetched, across all runs. */
    private fun secondPageRequestCount(): Int = requests.count {
        it.url.encodedPath.endsWith("/inbox") && it.url.parameters["page[offset]"] != null
    }

    @Test
    fun `a server refusing the filter gets a full fetch and no further delta attempts`() = runTest {
        val refusal = """{"errors":[{"status":"400","detail":"Filter parameter updated_since is not allowed."}]}"""
        val http = client { request ->
            val path = request.url.encodedPath
            when {
                path == "/users/me" -> respond(user, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, vndApi))
                request.url.parameters.contains("filter[updated_since]") ->
                    respond(refusal, HttpStatusCode.BadRequest, headersOf(HttpHeaders.ContentType, vndApi))
                else -> respond(empty, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, vndApi))
            }
        }
        val dao = mockk<MessageDao>(relaxed = true)
        val repo = MessageRepositoryImpl(dao, http, deltaSync = runner)

        repo.syncMessages("org")
        repo.syncMessages("org")
        repo.syncMessages("org")

        assertEquals(listOf(null, "2026-09-16T08:00:00Z", null, null), updatedSince("/users/u1/inbox"))
        assertTrue(store.stamps.getValue("org" to SyncResource.MESSAGES).deltaRejected)
        coVerify(exactly = 3) { dao.reconcile("org", any()) }
    }

    @Test
    fun `announcements ask once whether the server takes the filter`() = runTest {
        val http = client { request ->
            val path = request.url.encodedPath
            val headers = headersOf(HttpHeaders.ContentType, vndApi)
            when {
                path == "/users/me" -> respond(user, HttpStatusCode.OK, headers)
                request.url.parameters.contains("filter[updated_since]") ->
                    respond(filterRefusal, HttpStatusCode.BadRequest, headers)
                path.endsWith("/courses") -> respond(courses, HttpStatusCode.OK, headers)
                else -> respond(empty, HttpStatusCode.OK, headers)
            }
        }
        val dao = mockk<AnnouncementDao>(relaxed = true)
        val repo = AnnouncementRepositoryImpl(dao, http, runner, EnrolledCourseIdsCache())

        repo.syncAnnouncements("org")
        now += 60_000
        repo.syncAnnouncements("org")

        // The refused attempt stops at the user feed; the retry fetches everything.
        assertEquals(listOf(null, "2026-09-16T08:00:00Z", null), updatedSince("/users/u1/news"))
        assertEquals(listOf(null, null), updatedSince("/studip/news"))
        assertEquals(listOf(null, null), updatedSince("/courses/c1/news"))
        assertTrue(store.stamps.getValue("org" to SyncResource.NEWS).deltaRejected)
        coVerify(exactly = 2) { dao.reconcile("org", any()) }
    }

    @Test
    fun `announcements and events share one enrolled-course request`() = runTest {
        val http = client()
        val cache = EnrolledCourseIdsCache()
        val news = AnnouncementRepositoryImpl(mockk<AnnouncementDao>(relaxed = true), http, runner, cache)
        val events = EventRepositoryImpl(mockk<EventDao>(relaxed = true), http, runner, cache)

        val a = async { news.syncAnnouncements("org") }
        val b = async { events.syncEvents("org") }
        a.await()
        b.await()

        assertEquals(1, requests.count { it.url.encodedPath == "/users/u1/courses" })
        assertNull(updatedSince("/courses/c1/news").single())
        assertNull(updatedSince("/courses/c1/events").single())
    }
}
