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
import io.ktor.http.Url
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The user's course list is requested with `include=sem-class`, and the study
 * group flag survives the colour-group stamping into the semester write.
 */
class CourseStudyGroupSyncTest {

    private val vndApi = "application/vnd.api+json"

    @Test
    fun `semester sync requests sem-class and stores the study group flag`() = runTest {
        val requested = mutableListOf<Url>()
        val engine = MockEngine { request ->
            requested += request.url
            val path = request.url.encodedPath
            val body = when {
                path.endsWith("/users/me") -> """{"data":{"id":"u1","type":"users","attributes":{}}}"""
                path.endsWith("/users/u1/courses") ->
                    """{"data":[
                    {"id":"c1","type":"courses","attributes":{"title":"Analysis","course-type":null},
                     "relationships":{"sem-class":{"data":{"type":"sem-classes","id":"1"}}},
                     "meta":{"avatar":{"small":"https://x.local/pictures/avatars/course/nobody_small.png"}}},
                    {"id":"g1","type":"courses","attributes":{"title":"Lerngruppe","course-type":null},
                     "relationships":{"sem-class":{"data":{"type":"sem-classes","id":"99"}}}}
                ],"links":{"next":null}}"""
                path.endsWith("/users/u1/course-memberships") ->
                    """{"data":[
                    {"id":"m1","type":"course-memberships","attributes":{"group":5},
                     "relationships":{"course":{"data":{"type":"courses","id":"g1"}}}}
                ],"links":{"next":null}}"""
                else -> """{"data":[],"links":{"next":null}}"""
            }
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
        val client = JsonApiClient("https://x.local", tokenProvider = { "t" }, httpClient = http)
        val dao = mockk<CourseDao>(relaxed = true)
        every { dao.getAllForOrg("org") } returns flowOf(emptyList())
        val captured = slot<List<CourseEntity>>()
        coEvery { dao.replaceAllForSemester("sem1", "org", capture(captured)) } returns Unit

        CourseRepositoryImpl(dao, client).syncCoursesForSemester("sem1", "org")

        val courseRequest = requested.single { it.encodedPath.endsWith("/users/u1/courses") }
        assertEquals("sem-class", courseRequest.parameters["include"])
        assertEquals("sem1", courseRequest.parameters["filter[semester]"])
        val byId = captured.captured.associateBy { it.id }
        assertFalse(byId.getValue("c1").isStudyGroup)
        assertTrue(byId.getValue("g1").isStudyGroup)
        // Colour stamping copies the entity and must not reset the flag.
        assertEquals(5, byId.getValue("g1").colorGroup)
    }
}
