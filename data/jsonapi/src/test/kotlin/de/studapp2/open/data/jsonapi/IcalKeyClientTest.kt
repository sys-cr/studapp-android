// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import de.studapp2.open.core.domain.IcalKeyAnswer
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The calendar-key route as the app-connect contract defines it. */
class IcalKeyClientTest {

    private val base = "https://studip.example.org/jsonapi.php/v1"
    private val route = "app-connect/me/ical-key"

    private fun client(
        status: HttpStatusCode = HttpStatusCode.OK,
        body: String = "",
    ): Pair<IcalKeyClient, List<HttpRequestData>> {
        val seen = mutableListOf<HttpRequestData>()
        val engine = MockEngine { request ->
            seen += request
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val api = JsonApiClient(base, tokenProvider = { "t" }, httpClient = HttpClient(engine))
        return IcalKeyClient(api) to seen
    }

    @Test
    fun `the key and the webcal address come back from the route`() = runTest {
        val (keys, seen) = client(
            body = """
                {"data":{"key":"XtlMLwYW",
                 "subscribeUrl":"webcal://studip.example.org/dispatch.php/ical/index/XtlMLwYW",
                 "active":true}}
            """.trimIndent(),
        )

        val subscription = (keys.subscription(route) as IcalKeyAnswer.Key).subscription

        assertEquals("XtlMLwYW", subscription.key)
        assertEquals(
            "webcal://studip.example.org/dispatch.php/ical/index/XtlMLwYW",
            subscription.subscribeUrl,
        )
        assertEquals("/jsonapi.php/v1/app-connect/me/ical-key", seen.single().url.encodedPath)
    }

    @Test
    fun `a site that cannot be subscribed to hands out the key alone`() = runTest {
        val (keys, _) = client(body = """{"data":{"key":"XtlMLwYW","subscribeUrl":null,"active":true}}""")

        val subscription = (keys.subscription(route) as IcalKeyAnswer.Key).subscription

        assertEquals("XtlMLwYW", subscription.key)
        assertNull(subscription.subscribeUrl, "no address rather than one the calendar cannot use")
    }

    @Test
    fun `an address outside webcal is dropped, the key stays`() {
        listOf(
            """{"data":{"key":"XtlMLwYW","subscribeUrl":"https://evil.example/feed"}}""",
            """{"data":{"key":"XtlMLwYW","subscribeUrl":"webcal://"}}""",
            """{"data":{"key":"XtlMLwYW","subscribeUrl":42}}""",
        ).forEach { body ->
            val subscription = IcalKeyClient.decode(Json.parseToJsonElement(body).jsonObject)
            assertEquals("XtlMLwYW", subscription?.key, body)
            assertNull(subscription?.subscribeUrl, body)
        }
    }

    @Test
    fun `a site that switched the plugin or the feature off says so`() = runTest {
        listOf(
            """{"errors":[{"status":"404","code":"app-connect-ical-key-disabled"}]}""",
            """{"errors":[{"status":"404","code":"app-connect-disabled"}]}""",
            // The core's own answer: the plugin is gone.
            """{"errors":[{"status":"404","title":"Not Found"}]}""",
            "",
        ).forEach { body ->
            val (keys, _) = client(HttpStatusCode.NotFound, body)
            assertEquals(IcalKeyAnswer.SwitchedOff, keys.subscription(route), body)
        }
    }

    @Test
    fun `other refusals answer nothing`() = runTest {
        listOf(
            HttpStatusCode.Unauthorized to """{"errors":[{"status":"401","code":"app-connect-token-required"}]}""",
            HttpStatusCode.Forbidden to """{"errors":[{"status":"403","code":"app-connect-wrong-client"}]}""",
            HttpStatusCode.NotFound to """{"errors":[{"status":"404","code":"app-connect-unknown"}]}""",
            HttpStatusCode.InternalServerError to "",
        ).forEach { (status, body) ->
            val (keys, _) = client(status, body)
            assertEquals(IcalKeyAnswer.Unavailable, keys.subscription(route), status.toString())
        }
    }

    @Test
    fun `a site at its key limit is asked once and says so`() = runTest {
        val (keys, seen) = client(HttpStatusCode.TooManyRequests, """{"errors":[{"status":"429"}]}""")

        assertEquals(IcalKeyAnswer.TooManyNewKeys, keys.subscription(route))
        assertEquals(1, seen.size, "the limit runs for the hour; retrying only keeps the sheet waiting")
    }

    @Test
    fun `bodies outside the contract answer nothing`() {
        listOf(
            """{"data":{"key":""}}""",
            """{"data":{"key":42}}""",
            """{"data":{}}""",
            """{"data":[]}""",
            """{}""",
        ).forEach { body ->
            assertNull(IcalKeyClient.decode(Json.parseToJsonElement(body).jsonObject), body)
        }
    }

    @Test
    fun `the reset deletes the route and reports whether it worked`() = runTest {
        val (keys, seen) = client(HttpStatusCode.NoContent)

        assertTrue(keys.reset(route))
        assertEquals("DELETE", seen.single().method.value)
        assertEquals("/jsonapi.php/v1/app-connect/me/ical-key", seen.single().url.encodedPath)

        val (refusing, _) = client(HttpStatusCode.Forbidden, """{"errors":[{"status":"403"}]}""")
        assertFalse(refusing.reset(route))
    }
}
