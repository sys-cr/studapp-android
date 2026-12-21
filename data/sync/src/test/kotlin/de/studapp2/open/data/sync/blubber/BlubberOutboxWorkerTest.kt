// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.sync.blubber

import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberOutboxState
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.jsonapi.JsonApiException
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.UnknownHostException

class BlubberOutboxWorkerTest {
    private val client = mockk<JsonApiClient>()
    private val outbox = FakeOutboxRepository()
    private val comments = FakeCommentRepository()
    private val worker = BlubberOutboxWorker(client, outbox, comments, now = { START }, jitter = { 0.5 })

    @Test
    fun `a delivered message leaves the queue and appears in the channel`() = runTest {
        coEvery {
            client.postForResource<BlubberComment>(any(), any(), any())
        } returns comment("server-1", START + 1)

        worker.enqueue(THREAD, ORG, authorId = "u-me", content = "Hallo")
        worker.drain(ORG)

        assertTrue(outbox.all(ORG).isEmpty())
        assertEquals(listOf("server-1"), comments.all(THREAD, ORG).map { it.id })
    }

    @Test
    fun `an overloaded server means the message waits and tries again`() = runTest {
        coEvery { client.postForResource<BlubberComment>(any(), any(), any()) } throws JsonApiException(503, listOf())

        val queued = worker.enqueue(THREAD, ORG, authorId = "u-me", content = "Hallo")
        worker.drain(ORG)

        val stored = outbox.items.getValue(queued.id)
        assertEquals(1, stored.attempt)
        assertEquals(BlubberOutboxState.Pending(START + 2), stored.state)
    }

    @Test
    fun `a rejection stays on the message for the user to decide`() = runTest {
        coEvery { client.postForResource<BlubberComment>(any(), any(), any()) } throws JsonApiException(422, listOf())

        val queued = worker.enqueue(THREAD, ORG, authorId = "u-me", content = "Hallo")
        worker.drain(ORG)

        assertEquals(BlubberOutboxState.Failed(422), outbox.items.getValue(queued.id).state)
    }

    @Test
    fun `a retry does not post a message the channel already holds`() = runTest {
        coEvery { client.postForResource<BlubberComment>(any(), any(), any()) } throws JsonApiException(503, listOf())
        val queued = worker.enqueue(THREAD, ORG, authorId = "u-me", content = "Hallo")
        worker.drain(ORG)
        // The first attempt did get through; only its answer was lost.
        comments.upsertAll(listOf(comment("server-1", START + 1, authorId = "u-me", text = "Hallo")))

        worker.retry(queued.id, ORG)
        worker.drain(ORG)

        assertTrue(outbox.all(ORG).isEmpty())
        assertEquals(listOf("server-1"), comments.all(THREAD, ORG).map { it.id })
    }

    @Test
    fun `a second identical message is not mistaken for the first one on retry`() = runTest {
        // "ok" went out a moment ago and is in the channel …
        comments.upsertAll(listOf(comment("server-1", START - 5, text = "ok")))
        // … the second "ok" fails once and is retried within the clock-skew window.
        coEvery { client.postForResource<BlubberComment>(any(), any(), any()) } throws JsonApiException(503, listOf())
        val queued = worker.enqueue(THREAD, ORG, authorId = "u-me", content = "ok")
        worker.drain(ORG)
        coEvery {
            client.postForResource<BlubberComment>(any(), any(), any())
        } returns comment("server-2", START + 3, text = "ok")

        worker.retry(queued.id, ORG)
        worker.drain(ORG)

        assertTrue(outbox.all(ORG).isEmpty())
        assertEquals(listOf("server-1", "server-2"), comments.all(THREAD, ORG).map { it.id })
    }

    @Test
    fun `two identical queued messages are both delivered`() = runTest {
        coEvery { client.postForResource<BlubberComment>(any(), any(), any()) } throws JsonApiException(503, listOf())
        worker.enqueue(THREAD, ORG, authorId = "u-me", content = "ok")
        worker.enqueue(THREAD, ORG, authorId = "u-me", content = "ok")
        worker.drain(ORG)
        var next = 0
        coEvery {
            client.postForResource<BlubberComment>(any(), any(), any())
        } answers { comment("server-${++next}", START + next, text = "ok") }

        outbox.all(ORG).forEach { worker.retry(it.id, ORG) }
        worker.drain(ORG)

        assertTrue(outbox.all(ORG).isEmpty())
        assertEquals(listOf("server-1", "server-2"), comments.all(THREAD, ORG).map { it.id })
    }

    @Test
    fun `without a network the message waits instead of crashing the app`() = runTest {
        coEvery { client.postForResource<BlubberComment>(any(), any(), any()) } throws UnknownHostException("offline")

        val queued = worker.enqueue(THREAD, ORG, authorId = "u-me", content = "Hallo")
        worker.drain(ORG)

        val stored = outbox.items.getValue(queued.id)
        assertEquals(1, stored.attempt)
        assertEquals(BlubberOutboxState.Pending(START + 2), stored.state)
    }

    @Test
    fun `a message left in sending by a killed process is delivered on the next drain`() = runTest {
        coEvery {
            client.postForResource<BlubberComment>(any(), any(), any())
        } returns comment("server-1", START + 1)
        val queued = worker.enqueue(THREAD, ORG, authorId = "u-me", content = "Hallo")
        outbox.save(queued.copy(state = BlubberOutboxState.Sending))

        worker.drain(ORG)

        assertTrue(outbox.all(ORG).isEmpty())
        assertEquals(listOf("server-1"), comments.all(THREAD, ORG).map { it.id })
    }

    @Test
    fun `a discarded message is gone`() = runTest {
        val queued = worker.enqueue(THREAD, ORG, authorId = "u-me", content = "Hallo")
        worker.discard(queued.id, ORG)
        assertTrue(outbox.all(ORG).isEmpty())
    }

    private fun comment(id: String, mkdate: Long, authorId: String = "u-me", text: String = "Hallo") = BlubberComment(
        id = id,
        orgId = ORG,
        threadId = THREAD,
        authorId = authorId,
        authorName = "Ich",
        bodyHtml = text,
        bodyPlain = text,
        contentRaw = text,
        isWritable = true,
        mkdate = mkdate,
        chdate = mkdate,
    )
}
