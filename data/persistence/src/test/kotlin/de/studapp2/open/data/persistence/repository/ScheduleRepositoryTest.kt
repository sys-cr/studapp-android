// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.Semester
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.persistence.dao.ScheduleDao
import de.studapp2.open.data.persistence.entity.ScheduleSlotEntity
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The schedule endpoint rejects `page[limit]` with a 400, so the repo must use the
 * single-GET fetchList (no pagination param), and it selects the semester through
 * `filter[timestamp]`.
 */
class ScheduleRepositoryTest {

    private val vndApi = "application/vnd.api+json"

    private val semester = Semester(
        id = "sem-ws",
        title = "Winter 2026/27",
        token = "WiSe26",
        begin = 1_790_812_800L,
        end = 1_806_451_199L,
        isCurrent = false,
        visible = true,
        orgId = "org",
    )

    // One heterogeneous schedule payload: a course cycle date + a personal entry.
    private val schedulePayload = """
        {"data":[
          {"id":"cyc1","type":"seminar-cycle-dates","attributes":{
            "title":"TIWS Logik II","start":"10:15","end":"11:45","weekday":1,
            "locations":["INF.305"]}},
          {"id":"pers1","type":"schedule-entries","attributes":{
            "title":"Gym","start":"18:00","end":"19:00","weekday":3}}
        ]}
    """.trimIndent()

    @Test
    fun `fetches the chosen semester without page limit and keeps course dates and personal entries`() = runTest {
        val seenUrls = mutableListOf<String>()
        val engine = MockEngine { request ->
            seenUrls += request.url.toString()
            if (request.url.encodedPath.endsWith("/schedule")) {
                respond(schedulePayload, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, vndApi))
            } else {
                // /users/me
                respond(
                    """{"data":{"id":"u1","type":"users","attributes":{}}}""",
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, vndApi),
                )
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
        val client = JsonApiClient("https://x.local", tokenProvider = { "t" }, httpClient = http)
        val dao = mockk<ScheduleDao>(relaxed = true)
        val captured = slot<List<ScheduleSlotEntity>>()
        coEvery { dao.replaceSemester("org", "sem-ws", capture(captured)) } returns Unit

        ScheduleRepositoryImpl(dao, client).syncSchedule("org", semester)

        val scheduleUrl = Url(seenUrls.first { it.contains("/schedule") })
        assertFalse(scheduleUrl.toString().contains("page"), "schedule URL must not carry a page param: $scheduleUrl")
        // A timestamp inside the semester selects it on the server.
        val timestamp = scheduleUrl.parameters["filter[timestamp]"]?.toLong()
        assertTrue(timestamp != null && timestamp in semester.begin..semester.end, "timestamp: $timestamp")
        // Both the course date and the personal entry are kept, tagged with the semester.
        val byId = captured.captured.associateBy { it.id }
        assertEquals(setOf("cyc1", "pers1"), byId.keys)
        assertTrue(captured.captured.all { it.semesterId == "sem-ws" && it.orgId == "org" })
        val course = byId.getValue("cyc1")
        assertEquals(1, course.weekday)
        assertEquals(10 * 60 + 15, course.startMinutes)
        assertTrue(course.location?.contains("INF.305") == true)
        val personal = byId.getValue("pers1")
        assertEquals(3, personal.weekday)
        assertEquals(18 * 60, personal.startMinutes)
        assertNull(personal.courseId)
        assertNull(personal.location)
    }

    @Test
    fun `propagates the 400 the endpoint returns for page limit`() = runTest {
        val engine = MockEngine { request ->
            if (request.url.encodedPath.endsWith("/schedule")) {
                respondError(HttpStatusCode.BadRequest)
            } else {
                respond(
                    """{"data":{"id":"u1","type":"users","attributes":{}}}""",
                    HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, vndApi),
                )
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
        val client = JsonApiClient("https://x.local", tokenProvider = { "t" }, httpClient = http)
        val dao = mockk<ScheduleDao>(relaxed = true)

        // The repo does not swallow: a 400 throws. (The caller wraps in runCatching.)
        var threw = false
        try {
            ScheduleRepositoryImpl(dao, client).syncSchedule("org", semester)
        } catch (_: Throwable) {
            threw = true
        }
        assertTrue(threw)
    }
}
