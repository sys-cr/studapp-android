// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/** Sparse PATCH that reads back the updated resource, and DELETE, as editing an announcement uses them. */
class ResourceWriteClientTest {

    private val vndApi = "application/vnd.api+json"
    private val seen = mutableListOf<HttpRequestData>()

    private fun client(status: HttpStatusCode, body: String, contentType: String = vndApi): JsonApiClient {
        val engine = MockEngine { request ->
            seen += request
            respond(body, status, headersOf(HttpHeaders.ContentType, contentType))
        }
        val http = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        return JsonApiClient("https://studip.test/jsonapi.php/v1", tokenProvider = { "t" }, httpClient = http)
    }

    private fun HttpRequestData.bodyText(): String =
        (body as OutgoingContent.ByteArrayContent).bytes().decodeToString()

    @Test
    fun `a patch sends type, id and only the given attributes, escaped`() = runTest {
        val api = client(HttpStatusCode.OK, """{"data":{"type":"news","id":"n1","attributes":{"title":"Neu"}}}""")

        val title = api.patchForResource(
            "/news/n1",
            "news",
            "n1",
            mapOf("title" to JsonPrimitive("Neu \"zitiert\""), "content" to JsonPrimitive("Zeile 1\nZeile 2")),
        ) { it.attributes?.get("title")?.jsonPrimitive?.content }

        assertEquals("Neu", title)
        val request = seen.single()
        assertEquals(HttpMethod.Patch, request.method)
        assertEquals("/jsonapi.php/v1/news/n1", request.url.encodedPath)
        assertEquals("Bearer t", request.headers[HttpHeaders.Authorization])
        val data = Json.parseToJsonElement(request.bodyText()).jsonObject.getValue("data").jsonObject
        assertEquals("news", data.getValue("type").jsonPrimitive.content)
        assertEquals("n1", data.getValue("id").jsonPrimitive.content)
        val attributes = data.getValue("attributes").jsonObject
        assertEquals(setOf("title", "content"), attributes.keys)
        assertEquals("Neu \"zitiert\"", attributes.getValue("title").jsonPrimitive.content)
        assertEquals("Zeile 1\nZeile 2", attributes.getValue("content").jsonPrimitive.content)
    }

    @Test
    fun `a refused patch throws with the status`() = runTest {
        val api = client(HttpStatusCode.Forbidden, """{"errors":[{"status":"403","title":"Forbidden"}]}""")

        val error = assertThrows<JsonApiException> {
            api.patchForResource("/news/n1", "news", "n1", emptyMap()) { it }
        }

        assertEquals(403, error.httpStatus)
    }

    @Test
    fun `an accepted patch without a readable body returns no resource`() = runTest {
        val api = client(HttpStatusCode.OK, "")

        assertNull(api.patchForResource("/news/n1", "news", "n1", emptyMap()) { it })
    }

    @Test
    fun `a portal page is no confirmation of a patch`() = runTest {
        val api = client(HttpStatusCode.OK, "<html><body>WLAN-Anmeldung</body></html>", "text/html")

        assertThrows<UnreadableResponseException> {
            api.patchForResource("/news/n1", "news", "n1", emptyMap()) { it }
        }
    }

    @Test
    fun `a delete hits the resource and accepts no content`() = runTest {
        val api = client(HttpStatusCode.NoContent, "")

        api.delete("/news/n1")

        val request = seen.single()
        assertEquals(HttpMethod.Delete, request.method)
        assertEquals("/jsonapi.php/v1/news/n1", request.url.encodedPath)
    }

    @Test
    fun `a delete of a missing resource throws not found`() = runTest {
        val api = client(HttpStatusCode.NotFound, """{"errors":[{"status":"404"}]}""")

        assertEquals(404, assertThrows<JsonApiException> { api.delete("/news/n1") }.httpStatus)
    }
}
