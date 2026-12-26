// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.sync.blubber

import de.studapp2.open.core.domain.blubber.BlubberChatPerson
import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberPrivateChatDraft
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.jsonapi.JsonApiException
import de.studapp2.open.data.jsonapi.JsonApiResourceObject
import de.studapp2.open.data.persistence.toBlubberThread
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class BlubberConversationServiceTest {
    private val client = mockk<JsonApiClient>(relaxed = true)
    private val threads = FakeThreadRepository()
    private val comments = FakeCommentRepository()
    private val drafts = FakeDraftRepository()
    private val service = BlubberConversationService(client, threads, comments, drafts)
    private val draft = BlubberPrivateChatDraft(participants = listOf(LENA), message = "Hallo")

    @BeforeEach
    fun setUp() {
        coEvery { client.currentUserId() } returns ME
        coEvery { client.fetchOne<BlubberThread>(any(), any()) } returns mockk(relaxed = true)
        givenPost { null }
    }

    @Test
    fun `a chat that only could not be read back does not send its message again`() = runTest {
        coEvery { client.postForResource<String>("/blubber-threads", any(), any()) } returns THREAD
        coEvery { client.postForResource<BlubberComment>(COMMENTS, any(), any()) } returns null
        coEvery { client.fetchOne<BlubberThread>(any(), any()) } throws JsonApiException(503, emptyList())

        val first = service.startPrivateChat(draft, ORG) as BlubberStartResult.Incomplete
        assertTrue(first.draft.sent)

        val thread = mockk<BlubberThread>(relaxed = true)
        coEvery { client.fetchOne<BlubberThread>(any(), any()) } returns thread
        assertTrue(service.startPrivateChat(first.draft, ORG) is BlubberStartResult.Created)
        coVerify(exactly = 1) { client.postForResource<BlubberComment>(COMMENTS, any(), any()) }
    }

    @Test
    fun `a message whose answer was lost is not posted again`() = runTest {
        givenCreation { THREAD }
        givenPost { throw SocketTimeoutException("timeout") }
        val first = service.startPrivateChat(draft, ORG) as BlubberStartResult.Incomplete
        givenMessages(commentResource("c1", START, authorId = "u2"), commentResource("c2", START, ME, "Hallo"))

        val retry = service.startPrivateChat(first.draft, ORG)

        assertTrue(retry is BlubberStartResult.Created)
        coVerify(exactly = 1) { client.postForResource<BlubberComment>(COMMENTS, any(), any()) }
        assertEquals(setOf("c2"), comments.stored.keys)
    }

    @Test
    fun `a message that never arrived is posted on the retry`() = runTest {
        givenCreation { THREAD }
        givenPost { throw SocketTimeoutException("timeout") }
        val first = service.startPrivateChat(draft, ORG) as BlubberStartResult.Incomplete
        givenMessages()
        givenPost { null }

        assertTrue(service.startPrivateChat(first.draft, ORG) is BlubberStartResult.Created)
        coVerify(exactly = 2) { client.postForResource<BlubberComment>(COMMENTS, any(), any()) }
    }

    @Test
    fun `without knowing whether the message arrived nothing is posted`() = runTest {
        givenCreation { THREAD }
        givenPost { throw SocketTimeoutException("timeout") }
        val first = service.startPrivateChat(draft, ORG) as BlubberStartResult.Incomplete
        coEvery { client.fetchAllWithIncluded(COMMENTS, any(), any(), any()) } throws SocketTimeoutException("timeout")

        assertTrue(service.startPrivateChat(first.draft, ORG) is BlubberStartResult.Incomplete)
        coVerify(exactly = 1) { client.postForResource<BlubberComment>(COMMENTS, any(), any()) }
    }

    @Test
    fun `an own message with another text is not taken for the first one`() = runTest {
        givenCreation { THREAD }
        givenPost { throw SocketTimeoutException("timeout") }
        val first = service.startPrivateChat(draft, ORG) as BlubberStartResult.Incomplete
        givenMessages(commentResource("c1", START, ME, "Bis morgen"))
        givenPost { null }

        assertTrue(service.startPrivateChat(first.draft, ORG) is BlubberStartResult.Created)

        coVerify(exactly = 2) { client.postForResource<BlubberComment>(COMMENTS, any(), any()) }
        coVerify(exactly = 0) { client.patchForResource<BlubberComment>(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `the text stays open while the server certainly has no chat`() = runTest {
        val certain = listOf(
            UnknownHostException("studip.example.org"),
            ConnectException("refused"),
            JsonApiException(403, emptyList()),
        )
        certain.forEach { failure ->
            givenCreation { throw failure }
            val result = service.startPrivateChat(draft, ORG) as BlubberStartResult.Incomplete
            assertFalse(result.draft.messageFixed, "fixed after $failure")
            assertEquals(result.draft, service.unfinishedChat(ORG))
        }
    }

    @Test
    fun `the text is final once the server may have the chat`() = runTest {
        listOf(SocketTimeoutException("timeout"), JsonApiException(502, emptyList())).forEach { failure ->
            givenCreation { throw failure }
            val result = service.startPrivateChat(draft, ORG) as BlubberStartResult.Incomplete
            assertTrue(result.draft.messageFixed, "open after $failure")
            assertEquals(true, service.unfinishedChat(ORG)?.messageFixed)
        }
    }

    @Test
    fun `a later refusal does not undo an earlier request without an answer`() = runTest {
        givenCreation { throw SocketTimeoutException("timeout") }
        val first = service.startPrivateChat(draft, ORG) as BlubberStartResult.Incomplete
        givenOwnChats()
        givenCreation { throw UnknownHostException("studip.example.org") }

        val second = service.startPrivateChat(first.draft, ORG) as BlubberStartResult.Incomplete

        assertEquals(first.draft, second.draft)
        assertTrue(second.draft.messageFixed)
    }

    @Test
    fun `a chat whose answer was lost is used instead of a second one`() = runTest {
        givenCreation { throw SocketTimeoutException("timeout") }
        val first = service.startPrivateChat(draft, ORG) as BlubberStartResult.Incomplete
        givenOwnChats(chatResource(THREAD))
        givenMessages()

        val retry = service.startPrivateChat(first.draft, ORG)

        assertTrue(retry is BlubberStartResult.Created)
        coVerify(exactly = 1) { client.postForResource<String>("/blubber-threads", any(), any()) }
        coVerify(exactly = 1) { client.postForResource<BlubberComment>(COMMENTS, any(), any()) }
    }

    @Test
    fun `only a new and untouched chat of one's own is taken for the lost one`() = runTest {
        threads.upsertAll(listOf(checkNotNull(threadResource("known").toBlubberThread(ORG))))
        givenCreation { throw SocketTimeoutException("timeout") }
        val first = service.startPrivateChat(draft, ORG) as BlubberStartResult.Incomplete
        givenOwnChats(
            chatResource("known"),
            chatResource("text", content = "Anders"),
            chatResource("author", author = "u2"),
            chatResource("people", others = listOf("u2")),
            chatResource(THREAD),
        )
        givenMessages(commentResource("c1", START, authorId = ME))
        givenCreation { THREAD }

        assertTrue(service.startPrivateChat(first.draft, ORG) is BlubberStartResult.Created)
        coVerify(exactly = 2) { client.postForResource<String>("/blubber-threads", any(), any()) }
        coVerify(exactly = 1) { client.postForResource<BlubberComment>(COMMENTS, any(), any()) }
    }

    @Test
    fun `an app closed before the answer finds its chat again`() = runTest {
        // The process ends with the request: only what was stored before it is left.
        givenCreation { throw CancellationException("process ended") }
        runCatching { service.startPrivateChat(draft, ORG) }
        givenOwnChats(chatResource(THREAD))
        givenMessages()

        val stored = checkNotNull(service.unfinishedChat(ORG))
        assertTrue(service.startPrivateChat(stored, ORG) is BlubberStartResult.Created)

        coVerify(exactly = 1) { client.postForResource<String>("/blubber-threads", any(), any()) }
        assertNull(service.unfinishedChat(ORG))
    }

    @Test
    fun `an app closed while the message was sent does not send it again`() = runTest {
        givenCreation { THREAD }
        givenPost { throw CancellationException("process ended") }
        runCatching { service.startPrivateChat(draft, ORG) }
        givenMessages(commentResource("c1", START, ME, "Hallo"))

        val stored = checkNotNull(service.unfinishedChat(ORG))
        assertTrue(service.startPrivateChat(stored, ORG) is BlubberStartResult.Created)

        coVerify(exactly = 1) { client.postForResource<String>("/blubber-threads", any(), any()) }
        coVerify(exactly = 1) { client.postForResource<BlubberComment>(COMMENTS, any(), any()) }
    }

    @Test
    fun `a running attempt does not bring a removed draft back`() = runTest {
        givenCreation {
            runBlocking { drafts.save(ORG, null) }
            throw SocketTimeoutException("timeout")
        }

        assertEquals(BlubberStartResult.Removed, service.startPrivateChat(draft, ORG))

        assertNull(service.unfinishedChat(ORG))
    }

    @Test
    fun `an attempt whose draft is removed sends and stores nothing more`() = runTest {
        givenCreation {
            runBlocking { drafts.save(ORG, null) }
            THREAD
        }

        val result = service.startPrivateChat(draft, ORG)

        assertEquals(BlubberStartResult.Removed, result)
        assertNull(service.unfinishedChat(ORG))
        coVerify(exactly = 0) { client.writeRelationship(any(), any(), any(), any()) }
        coVerify(exactly = 0) { client.postForResource<BlubberComment>(COMMENTS, any(), any()) }
        assertTrue(threads.all(ORG).none { it.id == THREAD })
    }

    @Test
    fun `a discarded chat is forgotten`() = runTest {
        givenCreation { throw SocketTimeoutException("timeout") }
        service.startPrivateChat(draft, ORG)
        assertEquals(draft.participants, service.unfinishedChat(ORG)?.participants)

        service.discardUnfinishedChat(ORG)

        assertNull(service.unfinishedChat(ORG))
    }

    private fun givenCreation(answer: () -> String?) {
        coEvery { client.postForResource<String>("/blubber-threads", any(), any()) } answers { answer() }
    }

    private fun givenPost(answer: () -> BlubberComment?) {
        coEvery { client.postForResource<BlubberComment>(COMMENTS, any(), any()) } answers { answer() }
    }

    private fun givenMessages(vararg messages: JsonApiResourceObject) {
        coEvery { client.fetchAllWithIncluded(COMMENTS, any(), any(), any()) } returns
            (messages.toList() to emptyIncluded())
    }

    private fun givenOwnChats(vararg chats: JsonApiResourceObject) {
        coEvery { client.fetchAllWithIncluded("/users/$ME/blubber-threads", any(), any(), any()) } returns
            (chats.toList() to emptyIncluded())
    }

    private fun chatResource(
        id: String,
        content: String = "Hallo",
        author: String = ME,
        others: List<String> = emptyList(),
    ) = JsonApiResourceObject(
        id = id,
        type = "blubber-threads",
        attributes = buildJsonObject {
            put("content", content)
            put("context-type", "private")
            // A real server names the current time for a chat without messages.
            put("latest-activity", START)
        },
        relationships = buildJsonObject {
            putJsonObject("author") { putJsonObject("data") { put("id", author) } }
            putJsonObject("mentions") {
                putJsonArray("data") { (others + ME).forEach { addJsonObject { put("id", it) } } }
            }
        },
    )

    private companion object {
        const val ME = "u-me"
        const val COMMENTS = "/blubber-threads/$THREAD/comments"
    }
}

private val LENA = BlubberChatPerson("u2", "Lena Testfeld")
