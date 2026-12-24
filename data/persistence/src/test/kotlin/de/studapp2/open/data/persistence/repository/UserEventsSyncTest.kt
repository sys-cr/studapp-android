// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.jsonapi.JsonApiErrorObject
import de.studapp2.open.data.jsonapi.JsonApiException
import de.studapp2.open.data.persistence.dao.CourseDao
import de.studapp2.open.data.persistence.dao.EventDao
import de.studapp2.open.data.persistence.entity.EventEntity
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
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
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.util.Collections

/**
 * The app-connect calendar route (`userEvents`) in place of the core
 * aggregation: asked only where the discovery names it, read in two-week
 * windows, and left for the core path when it answers 404 or 401.
 */
class UserEventsSyncTest {

    private val vndApi = "application/vnd.api+json"
    private val zone = ZoneId.of("Europe/Berlin")

    // Tuesday, 3 November 2026, 14:00 in Berlin.
    private val now = Instant.parse("2026-11-03T13:00:00Z").toEpochMilli()
    private val today = Instant.parse("2026-11-02T23:00:00Z").epochSecond

    private val seen: MutableList<HttpRequestData> = Collections.synchronizedList(mutableListOf())

    private fun courseEvent(id: String, course: String, color: Int?) =
        """{"type":"course-events","id":"$id","attributes":{"title":"Mathe","start":"2026-11-04T10:15:00+01:00",""" +
            """"end":"2026-11-04T11:45:00+01:00","is-cancelled":false${color?.let { ",\"color\":$it" }.orEmpty()}},""" +
            """"relationships":{"owner":{"data":{"type":"courses","id":"$course"}}}}"""

    private fun calendarEvent(id: String) =
        """{"type":"calendar-events","id":"$id","attributes":{"title":"Lerngruppe",""" +
            """"start":"2026-11-05T18:00:00+01:00",""" +
            """"end":"2026-11-05T20:00:00+01:00","location":"Bibliothek"},""" +
            """"relationships":{"owner":{"data":{"type":"users","id":"u1"}}}}"""

    private fun document(vararg items: String) =
        """{"data":[${items.joinToString(",")}],"meta":{"page":{"offset":0,"limit":100,"total":${items.size}}}}"""

    private val coreRoutes = mapOf(
        "/users/me" to """{"data":{"id":"u1","type":"users","attributes":{}}}""",
        "/users/u1/events" to """{"data":[],"links":{"next":null}}""",
        "/users/u1/courses" to """{"data":[{"id":"c1","type":"courses","attributes":{}}],"links":{"next":null}}""",
        "/courses/c1/events" to
            """{"data":[{"id":"core1","type":"course-events","attributes":{"start":1000,"end":2000}}],""" +
            """"links":{"next":null}}""",
    )

    /** [calendar] answers the calendar route by window start; the core routes always answer. */
    private fun client(calendar: (timestamp: Long) -> Pair<HttpStatusCode, String>): JsonApiClient {
        val engine = MockEngine { request ->
            seen += request
            val path = request.url.encodedPath
            val (status, body) = when {
                path == "/app-connect/user-events" ->
                    calendar(request.url.parameters["filter[timestamp]"]!!.toLong())
                path in coreRoutes -> HttpStatusCode.OK to coreRoutes.getValue(path)
                else -> HttpStatusCode.NotFound to """{"errors":[{"status":"404"}]}"""
            }
            respond(body, status, headersOf(HttpHeaders.ContentType, vndApi))
        }
        val http = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        return JsonApiClient(baseUrl = "https://x.local", tokenProvider = { "token" }, httpClient = http)
    }

    private fun organizations(route: String?) = mockk<OrganizationRepository> {
        coEvery { getOrganizationById(ORG) } returns Organization(
            id = ORG,
            displayName = "Uni",
            shortTitle = "Uni",
            host = "x.local",
            oauth2AuthorizeUrl = "https://x.local/authorize",
            oauth2TokenUrl = "https://x.local/token",
            oauth2ClientId = "7",
            oauth2RedirectUri = "de.studapp2.open:/oauth2/callback",
            iconUrl = null,
            webHomeUrl = null,
            userEventsRoute = route,
        )
    }

    private val dao = mockk<EventDao>(relaxed = true)
    private val courses = mockk<CourseDao>(relaxed = true)

    private fun repository(route: String?, calendar: (Long) -> Pair<HttpStatusCode, String>) = EventRepositoryImpl(
        dao = dao,
        jsonApiClient = client(calendar),
        organizations = organizations(route),
        courseDao = courses,
        clock = { now },
        zone = { zone },
    )

    private fun calendarRequests() = seen.filter { it.url.encodedPath == "/app-connect/user-events" }

    private fun coreRequests() = seen.filter { request ->
        request.url.encodedPath.startsWith("/users/u1") || request.url.encodedPath.startsWith("/courses/")
    }

    @Test
    fun `the windows start at midnight and cover the list, home, widget and reminders`() {
        val starts = userEventsWindowStarts(now, zone)

        assertEquals(USER_EVENTS_PAST_WINDOWS + USER_EVENTS_FUTURE_WINDOWS, starts.size)
        assertEquals(today, starts[USER_EVENTS_PAST_WINDOWS])
        assertEquals(starts.sorted(), starts)
        starts.zipWithNext { a, b -> assertEquals(USER_EVENTS_WINDOW_STEP_SECONDS, b - a) }
        // Overlapping windows: no gap even when the server's two weeks end an hour early.
        assertTrue(USER_EVENTS_WINDOW_STEP_SECONDS < 14L * 24 * 3600)
        val day = 24L * 3600
        // The events list looks 30 days back and 14 ahead; reminders 14 days plus an hour.
        assertTrue(starts.first() <= today - 30 * day)
        assertTrue(starts.last() + 14 * day >= today + 14 * day + 3600)
    }

    @Test
    fun `an announced route replaces the core aggregation`() = runTest {
        val stored = slot<List<EventEntity>>()
        coEvery { dao.reconcile(ORG, capture(stored)) } returns Unit
        val repo = repository(ROUTE) { start ->
            if (start == today) {
                HttpStatusCode.OK to document(courseEvent("d1", "c1", color = 4), calendarEvent("p1"))
            } else {
                // The neighbouring window repeats the entry on its edge.
                HttpStatusCode.OK to document(courseEvent("d1", "c1", color = 4))
            }
        }

        repo.syncEvents(ORG)

        assertEquals(USER_EVENTS_PAST_WINDOWS + USER_EVENTS_FUTURE_WINDOWS, calendarRequests().size)
        assertEquals(
            userEventsWindowStarts(now, zone).toSet(),
            calendarRequests().map { it.url.parameters["filter[timestamp]"]!!.toLong() }.toSet(),
        )
        assertTrue(coreRequests().isEmpty(), "the core routes are not asked")
        val byId = stored.captured.associateBy { it.id }
        assertEquals(setOf("d1", "p1"), byId.keys)
        assertEquals("c1", byId.getValue("d1").courseId)
        assertNull(byId.getValue("p1").courseId, "a personal entry belongs to no course")
        assertEquals("Bibliothek", byId.getValue("p1").location)
        coVerify(exactly = 1) { courses.setServerColorGroups(ORG, mapOf("c1" to 4)) }
    }

    @Test
    fun `colour group 0 is a colour, an entry without one sets none`() = runTest {
        val repo = repository(ROUTE) {
            HttpStatusCode.OK to document(courseEvent("d1", "c1", 0), courseEvent("d2", "c2", null))
        }

        repo.syncEvents(ORG)

        coVerify(exactly = 1) { courses.setServerColorGroups(ORG, mapOf("c1" to 0)) }
    }

    @Test
    fun `without the feature the core path runs unchanged`() = runTest {
        val repo = repository(route = null) { error("the calendar route must not be asked") }

        repo.syncEvents(ORG)

        assertTrue(calendarRequests().isEmpty())
        assertTrue(seen.any { it.url.encodedPath == "/courses/c1/events" })
        coVerify(exactly = 0) { courses.setServerColorGroups(any(), any()) }
    }

    @Test
    fun `a 404 sends the run down the core path, whatever its code`() = runTest {
        listOf(
            """{"errors":[{"status":"404","code":"app-connect-feature-off"}]}""",
            """{"errors":[{"status":"404","code":"app-connect-disabled"}]}""",
            """{"errors":[{"status":"404","title":"Not Found"}]}""",
        ).forEach { body ->
            seen.clear()
            val stored = slot<List<EventEntity>>()
            coEvery { dao.reconcile(ORG, capture(stored)) } returns Unit
            val repo = repository(ROUTE) { HttpStatusCode.NotFound to body }

            repo.syncEvents(ORG)

            assertEquals(1, calendarRequests().size, "one request finds out: $body")
            assertEquals(setOf("core1"), stored.captured.map { it.id }.toSet(), body)
        }
    }

    @Test
    fun `a 401 after the token refresh sends the run down the core path`() = runTest {
        val repo = repository(ROUTE) {
            HttpStatusCode.Unauthorized to """{"errors":[{"status":"401","code":"app-connect-sign-in-required"}]}"""
        }

        repo.syncEvents(ORG)

        assertTrue(seen.any { it.url.encodedPath == "/courses/c1/events" })
    }

    @Test
    fun `a failing window keeps the cached rows and takes no core path`() = runTest {
        val repo = repository(ROUTE) { start ->
            if (start == today) {
                HttpStatusCode.OK to document(courseEvent("d1", "c1", 4))
            } else {
                HttpStatusCode.InternalServerError to """{"errors":[{"status":"500"}]}"""
            }
        }

        assertThrows<IOException> { repo.syncEvents(ORG) }

        coVerify(exactly = 0) { dao.reconcile(any(), any()) }
        coVerify { dao.insertAll(match { list -> list.map { it.id } == listOf("d1") }) }
        assertTrue(coreRequests().isEmpty())
    }

    @Test
    fun `only a 401, a 404 or a switched-off code count as an unavailable route`() {
        fun error(status: Int, code: String? = null) =
            JsonApiException(status, listOf(JsonApiErrorObject(status = "$status", code = code)))

        assertTrue(isCalendarRouteUnavailable(error(404)))
        assertTrue(isCalendarRouteUnavailable(error(404, "app-connect-feature-off")))
        assertTrue(isCalendarRouteUnavailable(error(401)))
        assertFalse(isCalendarRouteUnavailable(error(500)))
        assertFalse(isCalendarRouteUnavailable(error(400, "app-connect-invalid-timestamp")))
        assertFalse(isCalendarRouteUnavailable(error(429)))
    }

    private companion object {
        const val ORG = "x.local"
        const val ROUTE = "app-connect/user-events"
    }
}
