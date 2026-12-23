// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.data.jsonapi.JsonApiClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The course search reads a course's lecturers with one request and leaves tutors out. */
class CourseLecturerNamesTest {

    @Test
    fun `one filtered request yields the lecturers' names`() = runTest {
        val requested = mutableListOf<Url>()
        val engine = MockEngine { request ->
            requested += request.url
            respond(MEMBERSHIPS, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/vnd.api+json"))
        }
        val http = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        val client = JsonApiClient("https://x.local", tokenProvider = { "t" }, httpClient = http)

        val names = CourseRepositoryImpl(mockk(relaxed = true), client).courseLecturerNames("c1")

        assertEquals(listOf("Prof. Dr. Ada Lovelace"), names)
        val url = requested.single()
        assertEquals("dozent", url.parameters["filter[permission]"])
        assertEquals("user", url.parameters["include"])
    }

    private companion object {
        const val MEMBERSHIPS = """{"data":[
            {"id":"m1","type":"course-memberships","attributes":{"permission":"dozent"},
             "relationships":{"user":{"data":{"type":"users","id":"u1"}}}},
            {"id":"m2","type":"course-memberships","attributes":{"permission":"tutor"},
             "relationships":{"user":{"data":{"type":"users","id":"u2"}}}}
            ],"included":[
            {"id":"u1","type":"users","attributes":{"formatted-name":"Prof. Dr. Ada Lovelace"}},
            {"id":"u2","type":"users","attributes":{"formatted-name":"Alan Turing"}}
            ],"links":{"next":null}}"""
    }
}
