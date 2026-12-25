// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.sync.blubber

import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.jsonapi.JsonApiException
import de.studapp2.open.data.jsonapi.JsonApiResourceObject
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.net.SocketTimeoutException

class BlubberConversationServiceTest {
    private val client = mockk<JsonApiClient>(relaxed = true)
    private val threads = FakeThreadRepository()
    private val comments = FakeCommentRepository()
    private val service = BlubberConversationService(client, threads, comments)
    private val draft = BlubberPrivateChatDraft(participantIds = listOf("u2"), message = "Hallo")

    @BeforeEach
    fun setUp() {
        coEvery { client.currentUserId() } returns ME
        coEvery { client.fetchOne<BlubberThread>(any(), any()) } returns mockk(relaxed = true)
        coEvery { client.patchForResource<BlubberComment>(any(), any(), any(), any(), any()) } returns null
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
    fun `a text changed before the retry replaces the one that arrived`() = runTest {
        givenCreation { THREAD }
        givenPost { throw SocketTimeoutException("timeout") }
        val first = service.startPrivateChat(draft, ORG) as BlubberStartResult.Incomplete
        givenMessages(commentResource("c1", START, ME, "Hallo"))

        service.startPrivateChat(first.draft.copy(message = "Hallo zusammen"), ORG)

        coVerify(exactly = 1) { client.postForResource<BlubberComment>(COMMENTS, any(), any()) }
        coVerify {
            client.patchForResource<BlubberComment>(
                "/blubber-comments/c1",
                any(),
                "c1",
                mapOf("content" to JsonPrimitive("Hallo zusammen")),
                any(),
            )
        }
    }

    @Test
    fun `a chat whose answer was lost is used instead of a second one`() = runTest {
        givenCreation { throw SocketTimeoutException("timeout") }
        val first = service.startPrivateChat(draft, ORG) as BlubberStartResult.Incomplete
        givenOwnChats(chatResource(THREAD))
        givenMessages()

        // The text may change before the retry; the chat was requested with the old one.
        val retry = service.startPrivateChat(first.draft.copy(message = "Hallo zusammen"), ORG)

        assertTrue(retry is BlubberStartResult.Created)
        coVerify(exactly = 1) { client.postForResource<String>("/blubber-threads", any(), any()) }
        coVerify(exactly = 1) { client.postForResource<BlubberComment>(COMMENTS, any(), any()) }
    }

    @Test
    fun `only a new and untouched chat of one's own is taken for the lost one`() = runTest {
        threads.upsertAll(listOf(mockk(relaxed = true) { every { id } returns "known" }))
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
