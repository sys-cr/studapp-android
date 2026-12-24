// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WebLoginTicketClientTest {

    private val base = "https://studip.example.org/jsonapi.php/v1"

    private fun client(
        base: String = this.base,
        handler: (path: String, body: String) -> Pair<HttpStatusCode, String>,
    ): WebLoginTicketClient {
        val engine = MockEngine { request ->
            val body = (request.body as? TextContent)?.text ?: ""
            val (status, content) = handler(request.url.encodedPath, body)
            respond(content, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val http = HttpClient(engine) {
            install(ContentNegotiation) {
                json(
                    Json {
                        ignoreUnknownKeys = true
                        isLenient = true
                    },
                )
            }
        }
        return WebLoginTicketClient(
            JsonApiClient(base, tokenProvider = { "t" }, httpClient = http),
            jsonApiBaseUrl = base,
        )
    }

    @Test
    fun `posts to the discovery route with return_to and returns the one-time url`() = runTest {
        var seenPath = ""
        var seenBody = ""
        val c = client { path, body ->
            seenPath = path
            seenBody = body
            HttpStatusCode.Created to
                """{"data":{"url":"https://studip.example.org/plugins.php/appconnect/web/enter#abc",""" +
                """"expiresIn":60}}"""
        }
        val url = c.ticketUrl("app-connect/web-login", "dispatch.php/course/details/index?cid=c1")
        assertEquals("/jsonapi.php/v1/app-connect/web-login", seenPath)
        assertTrue(seenBody.contains("return_to"), "body must carry return_to: $seenBody")
        assertTrue(seenBody.contains("cid=c1"))
        assertEquals("https://studip.example.org/plugins.php/appconnect/web/enter#abc", url)
    }

    @Test
    fun `missing endpoint (404) yields null for graceful fallback`() = runTest {
        val c = client { _, _ -> HttpStatusCode.NotFound to "" }
        assertNull(c.ticketUrl("app-connect/web-login", "dispatch.php/start"))
    }

    @Test
    fun `non-https url is rejected`() = runTest {
        val c = client { _, _ -> HttpStatusCode.OK to """{"data":{"url":"http://evil.example/x"}}""" }
        assertNull(c.ticketUrl("app-connect/web-login", null))
    }

    @Test
    fun `malformed body yields null`() = runTest {
        val c = client { _, _ -> HttpStatusCode.OK to "not json" }
        assertNull(c.ticketUrl("app-connect/web-login", null))
    }

    @Test
    fun `an answer without a url in its data yields null`() = runTest {
        for (body in listOf(
            """{"data":null}""",
            """{"data":[]}""",
            """{"data":"x"}""",
            """{"data":{"url":null}}""",
            """{"data":{"url":{}}}""",
        )) {
            val c = client { _, _ -> HttpStatusCode.Created to body }
            assertNull(c.ticketUrl("app-connect/web-login", null), body)
        }
    }

    @Test
    fun `a url on another host is refused, however well formed`() = runTest {
        val c = client { _, _ ->
            HttpStatusCode.Created to
                """{"data":{"url":"https://evil.example/plugins.php/appconnect/web/enter#abc"}}"""
        }

        assertNull(c.ticketUrl("app-connect/web-login", null), "only the institution's own domain may be opened")
    }

    @Test
    fun `a url on a neighbouring host of the same domain is refused too`() = runTest {
        val c = client { _, _ ->
            HttpStatusCode.Created to
                """{"data":{"url":"https://sso.example.org/plugins.php/appconnect/web/enter#abc"}}"""
        }

        assertNull(c.ticketUrl("app-connect/web-login", null), "the discovery binds the site to one host")
    }

    @Test
    fun `a url on another port of the same host is refused`() = runTest {
        val c = client { _, _ ->
            HttpStatusCode.Created to
                """{"data":{"url":"https://studip.example.org:8443/plugins.php/appconnect/web/enter#abc"}}"""
        }

        assertNull(c.ticketUrl("app-connect/web-login", null), "the origin includes the port")
    }

    @Test
    fun `an explicit default port and an upper-case host are the same site`() = runTest {
        for (url in listOf(
            "https://studip.example.org:443/plugins.php/appconnect/web/enter#abc",
            "https://STUDIP.Example.org/plugins.php/appconnect/web/enter#abc",
        )) {
            val c = client { _, _ -> HttpStatusCode.Created to """{"data":{"url":"$url"}}""" }
            assertEquals(url, c.ticketUrl("app-connect/web-login", null))
        }
    }

    @Test
    fun `on a site under a subpath the url must stay inside it`() = runTest {
        val subpath = "https://uni.example/studip/jsonapi.php/v1"
        val inside = "https://uni.example/studip/plugins.php/appconnect/web/enter#abc"
        val outside = "https://uni.example/plugins.php/appconnect/web/enter#abc"

        val ok = client(subpath) { _, _ -> HttpStatusCode.Created to """{"data":{"url":"$inside"}}""" }
        assertEquals(inside, ok.ticketUrl("app-connect/web-login", null))

        val other = client(subpath) { _, _ -> HttpStatusCode.Created to """{"data":{"url":"$outside"}}""" }
        assertNull(other.ticketUrl("app-connect/web-login", null), "another installation on the same host")
    }
}
