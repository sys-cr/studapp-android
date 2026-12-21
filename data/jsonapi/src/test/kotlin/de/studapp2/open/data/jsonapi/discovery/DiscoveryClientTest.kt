// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi.discovery

import de.studapp2.open.core.connect.ConnectRequest
import de.studapp2.open.core.connect.DiscoveryOutcome
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.io.IOException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Real time (runBlocking): the client's time limit must not meet a virtual clock. */
class DiscoveryClientTest {

    private val site = ConnectRequest("studip.example.org")
    private val requests = mutableListOf<HttpRequestData>()
    private val logs = mutableListOf<String>()

    private fun client(
        timeoutMs: Long = 20_000,
        appVersion: String = "",
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): DiscoveryClient {
        val engine = MockEngine { request ->
            requests += request
            handler(request)
        }
        val http = HttpClient(engine) {
            followRedirects = false
            expectSuccess = false
        }
        return DiscoveryClient(appVersion, httpClient = http, timeoutMs = timeoutMs, log = { logs += it })
    }

    private fun fixture(name: String): String =
        requireNotNull(javaClass.getResource("/contract/discovery/$name")) { name }.readText()

    @Test
    fun `fetches over https from the fixed path and keeps the entity tag`() = runBlocking {
        val outcome = client {
            respond(fixture("full.json"), HttpStatusCode.OK, headersOf(HttpHeaders.ETag, "\"abc\""))
        }.discover(site)

        val found = outcome as DiscoveryOutcome.Found
        assertEquals("studip.example.org", found.organization.id)
        assertEquals("\"abc\"", found.etag)
        val url = requests.single().url
        assertEquals("https://studip.example.org/jsonapi.php/v1/app-connect/discovery", url.toString())
        assertNull(requests.single().headers[HttpHeaders.IfNoneMatch])
    }

    @Test
    fun `announces the app version, and never to the target of a redirect`() = runBlocking {
        val redirect = headersOf(HttpHeaders.Location, "https://elsewhere.example.net/")
        client(appVersion = "1.4.0") { respond("", HttpStatusCode.Found, redirect) }.discover(site)
        assertEquals("1.4.0", requests.single().headers["X-App-Version"])
        assertEquals("studip.example.org", requests.single().url.host)

        requests.clear()
        client { respond("", HttpStatusCode.NotFound) }.discover(site)
        assertNull(requests.single().headers["X-App-Version"])
    }

    @Test
    fun `sends the known entity tag and reports an unchanged answer`() = runBlocking {
        val outcome = client { respond("", HttpStatusCode.NotModified) }.discover(site, knownEtag = "\"abc\"")
        assertEquals(DiscoveryOutcome.NotModified, outcome)
        assertEquals("\"abc\"", requests.single().headers[HttpHeaders.IfNoneMatch])
    }

    @Test
    fun `a site below a path is asked below its base path and keeps it in its id`() = runBlocking {
        val request = ConnectRequest("example.org", basePath = "/lehre/Stud.IP_6")
        assertEquals(
            "https://example.org/lehre/Stud.IP_6/jsonapi.php/v1/app-connect/discovery",
            DiscoveryClient.discoveryUrl(request),
        )
        val body = fixture("full.json").replace("https://studip.example.org", "https://example.org/lehre/Stud.IP_6")
        val outcome = client { respond(body, HttpStatusCode.OK) }.discover(request)
        val org = (outcome as DiscoveryOutcome.Found).organization
        assertEquals("example.org/lehre/Stud.IP_6", org.id)
        assertEquals("example.org", org.host)
        assertEquals("https://example.org/lehre/Stud.IP_6/jsonapi.php/v1", org.jsonApiBaseUrl)
        assertEquals(
            "https://example.org/lehre/Stud.IP_6/jsonapi.php/v1/app-connect/discovery",
            requests.single().url.toString(),
        )
    }

    @Test
    fun `the root of a host is asked as before`() {
        assertEquals(
            "https://studip.example.org/jsonapi.php/v1/app-connect/discovery",
            DiscoveryClient.discoveryUrl(site),
        )
        assertEquals(
            "http://localhost:8032/studip/jsonapi.php/v1/app-connect/discovery",
            DiscoveryClient.discoveryUrl(ConnectRequest("localhost", 8032, basePath = "/studip")),
        )
    }

    @Test
    fun `the loopback test server is asked over plain http with its port`() = runBlocking {
        val body = fixture("minimal.json").replace("https://studip.example.org", "http://localhost:8032")
        val outcome = client { respond(body, HttpStatusCode.OK) }.discover(ConnectRequest("localhost", 8032))
        assertEquals("localhost:8032", (outcome as DiscoveryOutcome.Found).organization.id)
        assertEquals("http://localhost:8032/jsonapi.php/v1/app-connect/discovery", requests.single().url.toString())
    }

    @Test
    fun `status codes map to outcomes and a redirect is not followed`() = runBlocking {
        assertEquals(DiscoveryOutcome.NotEnabled, client { respond("", HttpStatusCode.NotFound) }.discover(site))
        assertEquals(
            DiscoveryOutcome.Failed(302),
            client {
                respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://evil.example.net/"))
            }.discover(site),
        )
        val broken = client { respond("oops", HttpStatusCode.InternalServerError) }
        assertEquals(DiscoveryOutcome.Failed(500), broken.discover(site))
    }

    @Test
    fun `contract verdicts come through`() = runBlocking {
        val tooNew = client { respond(fixture("payload-version-too-high.json"), HttpStatusCode.OK) }.discover(site)
        assertEquals(DiscoveryOutcome.UpdateRequired, tooNew)
        val crossHost = client { respond(fixture("cross-host-token-endpoint.json"), HttpStatusCode.OK) }.discover(site)
        assertEquals(DiscoveryOutcome.Invalid("oauth2.tokenEndpoint"), crossHost)
        assertTrue(logs.any { it.contains("oauth2.tokenEndpoint") })
    }

    @Test
    fun `an oversized answer is refused`() = runBlocking {
        val huge = " ".repeat(70 * 1024) + fixture("full.json")
        assertEquals(DiscoveryOutcome.Invalid("too-large"), client { respond(huge, HttpStatusCode.OK) }.discover(site))
    }

    @Test
    fun `network failures and timeouts are unreachable`() = runBlocking {
        assertEquals(DiscoveryOutcome.Unreachable, client { throw IOException("no route") }.discover(site))
        val slow = client(timeoutMs = 1_000) {
            delay(5_000)
            respond(fixture("full.json"), HttpStatusCode.OK)
        }
        assertEquals(DiscoveryOutcome.Unreachable, slow.discover(site))
    }
}
