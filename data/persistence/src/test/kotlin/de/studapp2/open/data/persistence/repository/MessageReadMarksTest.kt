// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.persistence.dao.MessageDao
import de.studapp2.open.data.persistence.entity.MessageEntity
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.net.UnknownHostException

/** A message read on the device stays read until the server knows. */
class MessageReadMarksTest {
    private var online = true
    private var readOnServer = false
    private var patches = 0
    private var whileFetching: suspend () -> Unit = {}
    private val stored = mutableListOf<MessageEntity>()
    private val dao = mockk<MessageDao>(relaxed = true) {
        coEvery { reconcile(any(), any()) } answers {
            stored.clear()
            stored.addAll(secondArg())
        }
    }
    private val client = JsonApiClient(
        baseUrl = "https://studip.example.org/v1",
        tokenProvider = { "t" },
        httpClient = HttpClient(
            MockEngine { request ->
                val path = request.url.encodedPath
                val body = when {
                    request.method == HttpMethod.Patch -> {
                        patches++
                        if (!online) throw UnknownHostException()
                        readOnServer = true
                        "{}"
                    }
                    path.endsWith("/inbox") -> inbox(readOnServer).also { whileFetching() }
                    path.endsWith("/outbox") -> """{"data":[]}"""
                    else -> """{"data":{"id":"u1","type":"users","attributes":{}}}"""
                }
                respond(body, headers = headersOf(HttpHeaders.ContentType, "application/vnd.api+json"))
            },
        ) { install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) } },
    )
    private val marks = MessageReadMarks()

    /** Every screen builds its own repository. */
    private fun messages() = MessageRepositoryImpl(dao, client, readMarks = marks)

    @Test
    fun `a mark that could not be sent goes out with the next sync`() = runTest {
        online = false
        messages().markRead("m1", ORG)
        online = true

        messages().syncMessages(ORG)

        assertEquals(true, readOnServer)
        assertEquals(listOf(true), stored.map { it.isRead })
    }

    @Test
    fun `an unsent mark is not overwritten by the server's answer`() = runTest {
        online = false
        messages().markRead("m1", ORG)

        messages().syncMessages(ORG)

        assertEquals(listOf(true), stored.map { it.isRead })
    }

    @Test
    fun `a message read while the mailbox is fetched stays read`() = runTest {
        whileFetching = { messages().markRead("m1", ORG) }

        messages().syncMessages(ORG)

        assertEquals(listOf(true), stored.map { it.isRead })
    }

    @Test
    fun `once the server knows, its answer counts again`() = runTest {
        messages().markRead("m1", ORG)
        readOnServer = false

        messages().syncMessages(ORG)

        assertEquals(listOf(false), stored.map { it.isRead })
        assertEquals(1, patches)
    }

    private fun inbox(isRead: Boolean) =
        """{"data":[{"id":"m1","type":"messages","attributes":{"subject":"Hallo","is-read":$isRead}}]}"""

    private companion object {
        const val ORG = "org"
    }
}
