// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.sync.blubber

import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.jsonapi.JsonApiException
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BlubberConversationServiceTest {
    private val client = mockk<JsonApiClient>(relaxed = true)
    private val service = BlubberConversationService(client, FakeThreadRepository(), FakeCommentRepository())

    @Test
    fun `a chat that only could not be read back does not send its message again`() = runTest {
        coEvery { client.postForResource<String>("/blubber-threads", any(), any()) } returns THREAD
        coEvery { client.postForResource<BlubberComment>(COMMENTS, any(), any()) } returns null
        coEvery { client.fetchOne<BlubberThread>(any(), any()) } throws JsonApiException(503, emptyList())
        val draft = BlubberPrivateChatDraft(participantIds = listOf("u2"), message = "Hallo")

        val first = service.startPrivateChat(draft, ORG) as BlubberStartResult.Incomplete
        assertEquals(draft.copy(threadId = THREAD, invited = true, sent = true), first.draft)

        val thread = mockk<BlubberThread>(relaxed = true)
        coEvery { client.fetchOne<BlubberThread>(any(), any()) } returns thread
        assertTrue(service.startPrivateChat(first.draft, ORG) is BlubberStartResult.Created)
        coVerify(exactly = 1) { client.postForResource<BlubberComment>(COMMENTS, any(), any()) }
    }

    private companion object {
        const val COMMENTS = "/blubber-threads/$THREAD/comments"
    }
}
