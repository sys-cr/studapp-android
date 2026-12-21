// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.persistence.dao.CourseDao
import de.studapp2.open.data.persistence.entity.CourseEntity
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/**
 * Locks down the per-course colour sync: the user's membership colour group
 * (`seminar_user.gruppe`, 0–8) is stored with the course, like iOS.
 */
class CourseColorSyncTest {

    private val vndApi = "application/vnd.api+json"

    private fun client(routes: Map<String, String>, failing: String? = null): JsonApiClient {
        val engine = MockEngine { request ->
            if (failing != null && request.url.encodedPath.endsWith(failing)) {
                return@MockEngine respond("", HttpStatusCode.InternalServerError)
            }
            val body = routes.entries.firstOrNull { request.url.encodedPath.endsWith(it.key) }?.value
                ?: """{"data":[],"links":{"next":null}}"""
            respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, vndApi))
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
    fun `stores the membership colour group with the course`() = runTest {
        val routes = mapOf(
            "/users/me" to """{"data":{"id":"u1","type":"users","attributes":{}}}""",
            "/users/u1/courses" to """{"data":[
                {"id":"c1","type":"courses","attributes":{"title":"Coloured","course-number":"X1"}},
                {"id":"c2","type":"courses","attributes":{"title":"Group zero","course-number":"X2"}},
                {"id":"c3","type":"courses","attributes":{"title":"Plain","course-number":"X3"}}
            ],"links":{"next":null}}""",
            "/users/u1/course-memberships" to """{"data":[
                {"id":"m1","type":"course-memberships","attributes":{"group":5},
                 "relationships":{"course":{"data":{"type":"courses","id":"c1"}}}},
                {"id":"m2","type":"course-memberships","attributes":{"group":0},
                 "relationships":{"course":{"data":{"type":"courses","id":"c2"}}}},
                {"id":"m3","type":"course-memberships","attributes":{},
                 "relationships":{"course":{"data":{"type":"courses","id":"c3"}}}}
            ],"links":{"next":null}}""",
        )
        val dao = mockk<CourseDao>(relaxed = true)
        coEvery { dao.getAllForOrg("org") } returns flowOf(emptyList())
        val captured = slot<List<CourseEntity>>()
        coEvery { dao.replaceAllForSemester(any(), any(), capture(captured)) } returns Unit

        CourseRepositoryImpl(dao, client(routes)).syncCoursesForSemester("sem1", "org")

        val byId = captured.captured.associateBy { it.id }
        // Group 0 is a colour, not "unset"; no group → no colour (hash fallback at render time).
        assertEquals(5, byId.getValue("c1").colorGroup)
        assertEquals(0, byId.getValue("c2").colorGroup)
        assertNull(byId.getValue("c3").colorGroup)
    }

    @Test
    fun `keeps the stored colours when the membership read fails`() = runTest {
        val routes = mapOf(
            "/users/me" to """{"data":{"id":"u1","type":"users","attributes":{}}}""",
            "/users/u1/courses" to """{"data":[
                {"id":"c1","type":"courses","attributes":{"title":"Coloured","course-number":"X1"}},
                {"id":"c2","type":"courses","attributes":{"title":"New","course-number":"X2"}}
            ],"links":{"next":null}}""",
        )
        val stored = CourseEntity(
            id = "c1", number = "X1", title = "Coloured", subtitle = null, description = null,
            courseType = null, location = null, semesterId = "sem1", orgId = "org", colorGroup = 5,
        )
        val dao = mockk<CourseDao>(relaxed = true)
        coEvery { dao.getAllForOrg("org") } returns flowOf(listOf(stored))
        val captured = slot<List<CourseEntity>>()
        coEvery { dao.replaceAllForSemester(any(), any(), capture(captured)) } returns Unit

        CourseRepositoryImpl(dao, client(routes, failing = "/course-memberships"))
            .syncCoursesForSemester("sem1", "org")

        val byId = captured.captured.associateBy { it.id }
        assertEquals(5, byId.getValue("c1").colorGroup)
        assertNull(byId.getValue("c2").colorGroup)
    }

    @Test
    fun `keeps a colour picked in the app over the one from Stud_IP`() = runTest {
        val routes = mapOf(
            "/users/me" to """{"data":{"id":"u1","type":"users","attributes":{}}}""",
            "/users/u1/courses" to """{"data":[
                {"id":"c1","type":"courses","attributes":{"title":"Coloured","course-number":"X1"}}
            ],"links":{"next":null}}""",
            "/users/u1/course-memberships" to """{"data":[
                {"id":"m1","type":"course-memberships","attributes":{"group":5},
                 "relationships":{"course":{"data":{"type":"courses","id":"c1"}}}}
            ],"links":{"next":null}}""",
        )
        val stored = CourseEntity(
            id = "c1", number = "X1", title = "Coloured", subtitle = null, description = null,
            courseType = null, location = null, semesterId = "sem1", orgId = "org", colorGroup = 2,
            colorChosen = true,
        )
        val dao = mockk<CourseDao>(relaxed = true)
        coEvery { dao.getAllForOrg("org") } returns flowOf(listOf(stored))
        val captured = slot<List<CourseEntity>>()
        coEvery { dao.replaceAllForSemester(any(), any(), capture(captured)) } returns Unit

        CourseRepositoryImpl(dao, client(routes)).syncCoursesForSemester("sem1", "org")

        val course = captured.captured.single()
        assertEquals(2, course.colorGroup)
        assertEquals(true, course.colorChosen)
    }
}
