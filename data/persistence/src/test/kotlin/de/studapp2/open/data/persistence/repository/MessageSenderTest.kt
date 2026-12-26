// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.MessageSendResult
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.persistence.dao.MessageDao
import de.studapp2.open.data.persistence.entity.MessageEntity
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
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Locks down sender-name resolution. The sender is a `sender` relationship, not
 * an attribute, so the inbox must request `?include=sender` and read the name
 * from the compound document's `included` users – otherwise the list and detail
 * show no sender at all.
 */
class MessageSenderTest {

    private val vndApi = "application/vnd.api+json"

    private val inboxPayload = """
        {"data":[
          {"id":"m1","type":"messages","attributes":{"subject":"Hi","is-read":false},
           "relationships":{"sender":{"data":{"type":"users","id":"u-sender"}}}}
        ],
        "included":[
          {"id":"u-sender","type":"users","attributes":{"formatted-name":"Prof. Dr. Ada Lovelace"}}
        ],
        "links":{"next":null}}
    """.trimIndent()

    @Test
    fun `resolves sender name via include and requests it`() = runTest {
        val seen = mutableListOf<String>()
        val engine = MockEngine { request ->
            seen += request.url.toString()
            val body = when {
                request.url.encodedPath.endsWith("/inbox") -> inboxPayload
                request.url.encodedPath.endsWith("/outbox") -> """{"data":[],"links":{"next":null}}"""
                else -> """{"data":{"id":"u1","type":"users","attributes":{}}}"""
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
        val dao = mockk<MessageDao>(relaxed = true)
        val captured = slot<List<MessageEntity>>()
        coEvery { dao.reconcile(any(), capture(captured)) } returns Unit

        MessageRepositoryImpl(dao, client).syncMessages("org")

        assertTrue(seen.any { it.contains("/inbox") && it.contains("include=sender") })
        val msg = captured.captured.single()
        assertEquals("u-sender", msg.senderId)
        assertEquals("Prof. Dr. Ada Lovelace", msg.senderName)
    }

    @Test
    fun `multi-recipient send posts all recipient ids`() = runTest {
        var postedBody: String? = null
        val engine = MockEngine { request ->
            if (request.url.encodedPath.endsWith("/messages")) {
                postedBody = (request.body as io.ktor.http.content.TextContent).text
            }
            respond("{}", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, vndApi))
        }
        val http = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        val client = JsonApiClient("https://x.local", tokenProvider = { "t" }, httpClient = http)

        val result = MessageRepositoryImpl(mockk(relaxed = true), client)
            .sendMessage(listOf("u1", "u2", "u1"), "Hi", "Body")

        org.junit.jupiter.api.Assertions.assertEquals(MessageSendResult.Sent, result)
        val body = postedBody!!
        org.junit.jupiter.api.Assertions.assertTrue(body.contains("\"id\":\"u1\""), body)
        org.junit.jupiter.api.Assertions.assertTrue(body.contains("\"id\":\"u2\""), body)
        // Deduplicated: "u1" appears once, not twice.
        org.junit.jupiter.api.Assertions.assertEquals(1, Regex("\"id\":\"u1\"").findAll(body).count())
    }

    @Test
    fun `aggregates inbox and outbox and returns the user id`() = runTest {
        // /users/me id = u1. The inbox carries a received message; the outbox a
        // sent one. syncMessages must merge both branches into the cache and
        // hand back the resolved user id so the caller can run the sender split.
        val inbox = """
            {"data":[
              {"id":"m-in","type":"messages","attributes":{"subject":"Hi","is-read":false},
               "relationships":{"sender":{"data":{"type":"users","id":"u-other"}}}}
            ],"included":[],"links":{"next":null}}
        """.trimIndent()
        val outbox = """
            {"data":[
              {"id":"m-out","type":"messages","attributes":{"subject":"Hi all","is-read":false},
               "relationships":{"sender":{"data":{"type":"users","id":"u1"}}}}
            ],"included":[],"links":{"next":null}}
        """.trimIndent()
        val engine = MockEngine { request ->
            val body = when {
                request.url.encodedPath.endsWith("/inbox") -> inbox
                request.url.encodedPath.endsWith("/outbox") -> outbox
                else -> """{"data":{"id":"u1","type":"users","attributes":{}}}"""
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
        val dao = mockk<MessageDao>(relaxed = true)
        val captured = slot<List<MessageEntity>>()
        coEvery { dao.reconcile(any(), capture(captured)) } returns Unit

        val userId = MessageRepositoryImpl(dao, client).syncMessages("org")

        assertEquals("u1", userId)
        val byId = captured.captured.associateBy { it.id }
        assertEquals("u-other", byId["m-in"]?.senderId)
        assertEquals("u1", byId["m-out"]?.senderId)
        // The received message keeps its server unread state…
        assertEquals(false, byId["m-in"]?.isRead)
        // …while the sent (outbox) message is stored as read: sent messages have
        // no unread semantics for the sender, so they never count as unread.
        assertEquals(true, byId["m-out"]?.isRead)
    }
}
