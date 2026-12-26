// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.LecturerSendError
import de.studapp2.open.core.domain.LecturerSendResult
import de.studapp2.open.core.domain.MessageSendResult
import de.studapp2.open.data.jsonapi.JsonApiClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.Instant

/** A text whose answer was lost is looked for on the server before it goes out again. */
class UnansweredMessageTest {
    private var posts = 0
    private var onPost: (suspend MockRequestHandleScope.() -> HttpResponseData) = { ok("{}") }
    private var listed: String? = LIST_NOTHING

    private val client = JsonApiClient(
        baseUrl = "https://studip.test/v1",
        tokenProvider = { "t" },
        httpClient = HttpClient(
            MockEngine { request ->
                val path = request.url.encodedPath
                when {
                    request.method == HttpMethod.Post -> {
                        posts++
                        onPost()
                    }
                    path.endsWith("/users/me") -> ok("""{"data":{"id":"u-me","type":"users","attributes":{}}}""")
                    path.endsWith("/memberships") -> ok(MEMBERS)
                    else -> ok(listed ?: throw IOException("offline"))
                }
            },
        ) { install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) } },
    )
    private val messages = MessageRepositoryImpl(mockk(relaxed = true), client)
    private val news = AnnouncementRepositoryImpl(mockk(relaxed = true), client)

    @Test
    fun `a message that arrived without an answer counts as sent`() = runTest {
        onPost = { throw SocketTimeoutException("timeout") }
        listed = outbox("Hallo", "u1")

        assertEquals(MessageSendResult.Sent, send())
    }

    @Test
    fun `a message whose arrival nobody can tell is looked for before it goes out again`() = runTest {
        onPost = { throw SocketTimeoutException("timeout") }
        listed = null
        assertEquals(MessageSendResult.Unconfirmed, send())
        assertEquals(MessageSendResult.Unconfirmed, send())
        assertEquals(1, posts)

        listed = outbox("Hallo", "u1")
        assertEquals(MessageSendResult.Sent, send())
        assertEquals(1, posts)
    }

    @Test
    fun `a message that never arrived goes out on the second try`() = runTest {
        onPost = { throw SocketTimeoutException("timeout") }
        assertEquals(MessageSendResult.Unconfirmed, send())

        onPost = { ok("{}") }
        assertEquals(MessageSendResult.Sent, send())
        assertEquals(2, posts)
    }

    @Test
    fun `the same text to somebody else, or from before, is another message`() = runTest {
        onPost = { throw SocketTimeoutException("timeout") }
        listed = outbox("Hallo", "u2")
        assertEquals(MessageSendResult.Unconfirmed, send())

        listed = outbox("Hallo", "u1", mkdate = Instant.now().minusSeconds(3_600))
        onPost = { ok("{}") }
        assertEquals(MessageSendResult.Sent, send())
        assertEquals(2, posts)
    }

    @Test
    fun `a refusal and a missing connection are plain failures`() = runTest {
        onPost = { respond("{}", HttpStatusCode.Forbidden) }
        assertEquals(MessageSendResult.Failed, send())
        onPost = { throw UnknownHostException("offline") }
        assertEquals(MessageSendResult.Failed, send())
    }

    @Test
    fun `without a connection the second try is a plain failure too`() = runTest {
        onPost = { throw UnknownHostException("offline") }
        listed = null
        assertEquals(MessageSendResult.Failed, send())
        assertEquals(MessageSendResult.Failed, send())
    }

    @Test
    fun `a missing connection does not forget an earlier lost answer`() = runTest {
        onPost = { throw SocketTimeoutException("timeout") }
        assertEquals(MessageSendResult.Unconfirmed, send())
        onPost = { throw UnknownHostException("offline") }
        assertEquals(MessageSendResult.Failed, send())

        listed = outbox("Hallo", "u1")
        assertEquals(MessageSendResult.Sent, send())
        assertEquals(2, posts)
    }

    @Test
    fun `the same message sent twice on purpose goes out twice`() = runTest {
        listed = outbox("Hallo", "u1")

        assertEquals(MessageSendResult.Sent, send())
        assertEquals(MessageSendResult.Sent, send())

        assertEquals(2, posts)
    }

    @Test
    fun `a mass mail is not sent to everyone twice`() = runTest {
        onPost = { respond("{}", HttpStatusCode.GatewayTimeout) }
        val unconfirmed = LecturerSendResult.Failed(LecturerSendError.Unconfirmed)
        assertEquals(unconfirmed, messages.sendCourseMassMail("c1", "Betreff", "Hallo"))

        // Stud.IP adds the person u2 forwards their messages to.
        listed = outbox("Hallo", "u1", "u2", "u-forward")
        assertEquals(LecturerSendResult.Sent(2), messages.sendCourseMassMail("c1", "Betreff", "Hallo"))
        assertEquals(1, posts)
    }

    @Test
    fun `an announcement is not published twice`() = runTest {
        onPost = { throw SocketTimeoutException("timeout") }
        val unconfirmed = LecturerSendResult.Failed(LecturerSendError.Unconfirmed)
        assertEquals(unconfirmed, news.createCourseAnnouncement("c1", "Titel", "Hallo", null))

        listed = """{"data":[{"id":"n1","type":"news","attributes":{"title":"Titel",
            "content":"<!--HTML--><p>Hallo</p>","mkdate":"${Instant.now()}"}}]}"""
        assertEquals(LecturerSendResult.Sent(null), news.createCourseAnnouncement("c1", "Titel", "Hallo", null))
        assertEquals(1, posts)
    }

    private suspend fun send() = messages.sendMessage(listOf("u1"), "Betreff", "Hallo")

    private fun outbox(body: String, vararg recipients: String, mkdate: Instant = Instant.now()): String {
        val people = recipients.joinToString(",") { """{"type":"users","id":"$it"}""" }
        return """{"data":[{"id":"m1","type":"messages",
            "attributes":{"subject":"Betreff","message":"$body","mkdate":"$mkdate"},
            "relationships":{"recipients":{"data":[$people]}}}]}"""
    }

    private fun MockRequestHandleScope.ok(body: String) =
        respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/vnd.api+json"))

    private companion object {
        const val LIST_NOTHING = """{"data":[]}"""
        const val MEMBERS = """{"data":[
            {"id":"m1","type":"course-memberships","relationships":{"user":{"data":{"type":"users","id":"u1"}}}},
            {"id":"m2","type":"course-memberships","relationships":{"user":{"data":{"type":"users","id":"u2"}}}}]}"""
    }
}
