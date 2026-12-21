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
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test

/** Reproduces the live `/users/me` document to guard against "Could not load profile." */
class UserProfileTest {

    // Like a real answer: attributes + a big relationships block + meta avatar.
    private val usersMe = """
        {"data":{"type":"users","id":"deadbeef","attributes":{
            "username":"dev_student","formatted-name":"Dev Student","family-name":"Student",
            "given-name":"Dev","name-prefix":"","name-suffix":"","permission":"autor",
            "email":"dev_student@example.org"},
          "relationships":{
            "courses":{"links":{"related":"/jsonapi.php/v1/users/deadbeef/courses"}},
            "contacts":{"links":{"related":"/jsonapi.php/v1/users/deadbeef/contacts"}}},
          "meta":{"avatar":{"normal":"https://studip.example.org/a.webp"}},
          "links":{"self":"/jsonapi.php/v1/users/deadbeef"}}}
    """.trimIndent()

    @Test
    fun `fetchProfile decodes the live users-me document`() = runTest {
        val engine = MockEngine {
            respond(usersMe, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/vnd.api+json"))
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

        val profile = UserRepositoryImpl(client).fetchProfile("org")

        assertNotNull(profile, "profile must decode from a valid /users/me document")
        assertEquals("Dev Student", profile!!.fullName)
        assertEquals("dev_student", profile.username)
        assertEquals("dev_student@example.org", profile.email)
    }
}
