// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import de.studapp2.open.core.connect.DeviceIdentity
import de.studapp2.open.core.connect.RegistrationOutcome
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DeviceRegistrationClientTest {

    private val base = "https://studip.example.org/jsonapi.php/v1"
    private val device = DeviceIdentity("0f8b2c1e-2a3b-4c5d-8e9f-0a1b2c3d4e5f", "Pixel 8")
    private val requests = mutableListOf<HttpRequestData>()
    private val pauses = mutableListOf<Long>()

    private fun registrar(vararg answers: HttpStatusCode?): DeviceRegistrationClient {
        var call = 0
        val engine = MockEngine { request ->
            requests += request
            val status = answers[minOf(call++, answers.size - 1)]
            when (status) {
                null -> throw IOException("offline")
                else -> respond(
                    """{"data":{"type":"app-connect-devices","id":"x","attributes":{}}}""",
                    status,
                    headersOf(HttpHeaders.ContentType, "application/vnd.api+json"),
                )
            }
        }
        val client = JsonApiClient(base, tokenProvider = { "token" }, httpClient = HttpClient(engine))
        return DeviceRegistrationClient(client, pause = { pauses += it }, log = {})
    }

    @Test
    fun `registers the device as a JSON-API resource with the bearer token`() = runTest {
        assertEquals(RegistrationOutcome.Registered, registrar(HttpStatusCode.Created).register(device))

        val request = requests.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("$base/app-connect/devices", request.url.toString())
        assertEquals("Bearer token", request.headers[HttpHeaders.Authorization])
        val body = Json.parseToJsonElement(
            ((request.body as OutgoingContent.ByteArrayContent).bytes()).decodeToString(),
        ).jsonObject.getValue("data").jsonObject
        assertEquals("app-connect-devices", body.getValue("type").jsonPrimitive.content)
        val attributes = body.getValue("attributes").jsonObject
        assertEquals(device.deviceId, attributes.getValue("device-id").jsonPrimitive.content)
        assertEquals("Pixel 8", attributes.getValue("device-name").jsonPrimitive.content)
        assertEquals("android", attributes.getValue("platform").jsonPrimitive.content)
    }

    @Test
    fun `an already bound sign-in counts as done`() = runTest {
        assertEquals(RegistrationOutcome.AlreadyRegistered, registrar(HttpStatusCode.Conflict).register(device))
    }

    @Test
    fun `a refused account is final and named`() = runTest {
        fun refusing(code: String): DeviceRegistrationClient {
            val engine = MockEngine { request ->
                requests += request
                respond(
                    """{"errors":[{"status":"403","code":"$code"}]}""",
                    HttpStatusCode.Forbidden,
                    headersOf(HttpHeaders.ContentType, "application/vnd.api+json"),
                )
            }
            val http = HttpClient(engine) { install(ContentNegotiation) { json() } }
            val client = JsonApiClient(base, tokenProvider = { "token" }, httpClient = http)
            return DeviceRegistrationClient(client, pause = { pauses += it }, log = {})
        }
        assertEquals(RegistrationOutcome.AccessBlocked, refusing("app-connect-access-blocked").register(device))
        assertEquals(RegistrationOutcome.AccessPrivileged, refusing("app-connect-access-privileged").register(device))
        assertEquals(
            RegistrationOutcome.AttestationRequired,
            refusing("app-connect-attestation-required").register(device),
        )
        assertEquals(RegistrationOutcome.Failed, refusing("app-connect-wrong-client").register(device))
        assertEquals(4, requests.size)
    }

    @Test
    fun `network and server errors are retried with growing pauses`() = runTest {
        val outcome = registrar(null, HttpStatusCode.BadGateway, HttpStatusCode.Created).register(device)
        assertEquals(RegistrationOutcome.Registered, outcome)
        assertEquals(3, requests.size)
        assertEquals(listOf(1_000L, 2_000L), pauses)
    }

    @Test
    fun `a final rejection is not retried, lasting failures give up`() = runTest {
        assertEquals(RegistrationOutcome.Failed, registrar(HttpStatusCode.UnprocessableEntity).register(device))
        assertEquals(1, requests.size)
        requests.clear()
        assertEquals(RegistrationOutcome.Failed, registrar(HttpStatusCode.ServiceUnavailable).register(device))
        assertEquals(4, requests.size)
    }
}
