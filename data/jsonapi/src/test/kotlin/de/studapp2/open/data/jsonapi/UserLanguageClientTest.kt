// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** The profile-language route as the app-connect contract defines it. */
class UserLanguageClientTest {

    private val base = "https://studip.example.org/jsonapi.php/v1"
    private val route = "app-connect/user-language"

    private fun client(status: HttpStatusCode = HttpStatusCode.OK, body: String): Pair<UserLanguageClient, List<Url>> {
        val seen = mutableListOf<Url>()
        val engine = MockEngine { request ->
            seen += request.url
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val api = JsonApiClient(base, tokenProvider = { "t" }, httpClient = HttpClient(engine))
        return UserLanguageClient(api) to seen
    }

    @Test
    fun `the profile locale comes back as the app language`() = runTest {
        val (languages, seen) = client(body = """{"data":{"language":"en_GB","source":"profile"}}""")

        assertEquals("en", languages.appLanguage(route))
        assertEquals("/jsonapi.php/v1/app-connect/user-language", seen.single().encodedPath)
    }

    @Test
    fun `the site default counts like a profile language`() = runTest {
        val (languages, _) = client(body = """{"data":{"language":"de_DE","source":"default"}}""")

        assertEquals("de", languages.appLanguage(route))
    }

    @Test
    fun `a site without the plugin or a signed-out request answers nothing`() = runTest {
        listOf(HttpStatusCode.NotFound, HttpStatusCode.Unauthorized).forEach { status ->
            val (languages, _) = client(status, """{"errors":[{"status":"${status.value}"}]}""")
            assertNull(languages.appLanguage(route), status.toString())
        }
    }

    @Test
    fun `bodies outside the contract and unshipped languages answer nothing`() {
        listOf(
            """{"data":{"language":"fr_FR","source":"profile"}}""",
            """{"data":{"language":42}}""",
            """{"data":{}}""",
            """{"data":[]}""",
            """{}""",
        ).forEach { body ->
            assertNull(UserLanguageClient.decode(Json.parseToJsonElement(body).jsonObject), body)
        }
    }
}
