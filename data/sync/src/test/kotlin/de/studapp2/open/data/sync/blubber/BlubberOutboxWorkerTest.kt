// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.sync.blubber

import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberOutboxState
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.jsonapi.JsonApiException
import de.studapp2.open.data.jsonapi.JsonApiResourceObject
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class BlubberOutboxWorkerTest {
    private val client = mockk<JsonApiClient>()
    private val outbox = FakeOutboxRepository()
    private val comments = FakeCommentRepository()
    private val worker = BlubberOutboxWorker(client, outbox, comments, now = { START }, jitter = { 0.5 })

    @BeforeEach
    fun setUp() {
        givenOnServer()
        coEvery { client.serverClockOffset() } returns 0
        coEvery { client.currentUserId() } returns "u-me"
    }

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
    fun `a message discarded while it is on its way does not come back`() = runTest {
        var queued = ""
        coEvery { client.postForResource<BlubberComment>(any(), any(), any()) } coAnswers {
            worker.discard(queued, ORG)
            throw SocketTimeoutException("timeout")
        }

        queued = worker.enqueue(THREAD, ORG, authorId = "u-me", content = "Hallo").id
        worker.drain(ORG)

        assertTrue(outbox.all(ORG).isEmpty())
    }

    @Test
    fun `a retry leaves a message alone that is on its way`() = runTest {
        var queued = ""
        coEvery { client.postForResource<BlubberComment>(any(), any(), any()) } coAnswers {
            worker.retry(queued, ORG)
            assertEquals(BlubberOutboxState.Sending, outbox.items.getValue(queued).state)
            throw JsonApiException(422, listOf())
        }

        queued = worker.enqueue(THREAD, ORG, authorId = "u-me", content = "Hallo").id
        worker.drain(ORG)

        assertEquals(BlubberOutboxState.Failed(422), outbox.items.getValue(queued).state)
    }

    @Test
    fun `messages of another site stay where they are`() = runTest {
        coEvery {
            client.postForResource<BlubberComment>(any(), any(), any())
        } returns comment("server-1", START + 1)
        val other = worker.enqueue(THREAD, "other", authorId = "u-me", content = "Hallo")

        worker.drain(ORG)

        assertEquals(listOf(other), outbox.all("other"))
        coVerify(exactly = 0) { client.postForResource<BlubberComment>(any(), any(), any()) }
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
    fun `a retry asks the server for a message whose answer was lost`() = runTest {
        coEvery { client.postForResource<BlubberComment>(any(), any(), any()) } throws SocketTimeoutException("timeout")
        val queued = worker.enqueue(THREAD, ORG, authorId = "u-me", content = "Hallo")
        worker.drain(ORG)
        givenOnServer(commentResource("server-1", START + 1, authorId = "u-me", text = "Hallo"))

        worker.retry(queued.id, ORG)
        worker.drain(ORG)

        coVerify(exactly = 1) { client.postForResource<BlubberComment>(any(), any(), any()) }
        assertTrue(outbox.all(ORG).isEmpty())
        assertEquals(listOf("server-1"), comments.all(THREAD, ORG).map { it.id })
    }

    @Test
    fun `a device clock that is ahead does not hide a delivered message`() = runTest {
        coEvery { client.serverClockOffset() } returns -HOUR
        val sent = commentResource("server-1", START - HOUR + 1, authorId = "u-me", text = "Hallo")
        val since = "filter[since]"
        coEvery {
            client.fetchAllWithIncluded(any(), any(), match { it.getValue(since) < isoSeconds(START - HOUR) }, any())
        } returns (listOf(sent) to emptyIncluded())
        coEvery { client.postForResource<BlubberComment>(any(), any(), any()) } throws SocketTimeoutException("timeout")
        val queued = worker.enqueue(THREAD, ORG, authorId = "u-me", content = "Hallo")
        worker.drain(ORG)

        worker.retry(queued.id, ORG)
        worker.drain(ORG)

        coVerify(exactly = 1) { client.postForResource<BlubberComment>(any(), any(), any()) }
        assertEquals(listOf("server-1"), comments.all(THREAD, ORG).map { it.id })
    }

    @Test
    fun `a retry that cannot ask the server waits instead of posting`() = runTest {
        coEvery { client.postForResource<BlubberComment>(any(), any(), any()) } throws SocketTimeoutException("timeout")
        val queued = worker.enqueue(THREAD, ORG, authorId = "u-me", content = "Hallo")
        worker.drain(ORG)
        coEvery { client.fetchAllWithIncluded(any(), any(), any(), any()) } throws UnknownHostException("offline")

        worker.retry(queued.id, ORG)
        worker.drain(ORG)

        coVerify(exactly = 1) { client.postForResource<BlubberComment>(any(), any(), any()) }
        val stored = outbox.items.getValue(queued.id)
        assertEquals(2, stored.attempt)
        assertEquals(BlubberOutboxState.Pending(START + 4), stored.state)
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
    fun `what somebody else queued on this device is dropped, never sent`() = runTest {
        worker.enqueue(THREAD, ORG, authorId = "u-before", content = "Hallo")

        worker.drain(ORG)

        coVerify(exactly = 0) { client.postForResource<BlubberComment>(any(), any(), any()) }
        assertTrue(outbox.all(ORG).isEmpty())
    }

    @Test
    fun `while nobody can say who is signed in the message waits`() = runTest {
        coEvery { client.currentUserId() } returns null
        worker.enqueue(THREAD, ORG, authorId = "u-me", content = "Hallo")

        worker.drain(ORG)

        coVerify(exactly = 0) { client.postForResource<BlubberComment>(any(), any(), any()) }
        assertEquals(1, outbox.all(ORG).size)
    }

    @Test
    fun `nothing is queued once the session has ended`() = runTest {
        val ended = BlubberOutboxWorker(client, outbox, comments, beforeSave = { throw CancellationException("ended") })

        assertThrows<CancellationException> { ended.enqueue(THREAD, ORG, authorId = "u-me", content = "Hallo") }

        assertTrue(outbox.all(ORG).isEmpty())
    }

    @Test
    fun `a message is sent again without a chat being open`() = runTest {
        var clock = START
        val worker = BlubberOutboxWorker(client, outbox, comments, now = { clock }, jitter = { 0.5 })
        coEvery { client.postForResource<BlubberComment>(any(), any(), any()) } throws UnknownHostException("offline")
        worker.enqueue(THREAD, ORG, authorId = "u-me", content = "Hallo")
        val draining = backgroundScope.launch { worker.keepDraining(ORG) }
        runCurrent()
        assertEquals(1, outbox.all(ORG).size)

        coEvery { client.postForResource<BlubberComment>(any(), any(), any()) } returns comment("server-1", START + 1)
        clock += 60
        testScheduler.advanceTimeBy(60_000)

        assertTrue(outbox.all(ORG).isEmpty())
        draining.cancel()
    }

    @Test
    fun `a discarded message is gone`() = runTest {
        val queued = worker.enqueue(THREAD, ORG, authorId = "u-me", content = "Hallo")
        worker.discard(queued.id, ORG)
        assertTrue(outbox.all(ORG).isEmpty())
    }

    private fun givenOnServer(vararg resources: JsonApiResourceObject) {
        coEvery { client.fetchAllWithIncluded(any(), any(), any(), any()) } returns
            (resources.toList() to emptyIncluded())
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

    private companion object {
        const val HOUR = 3_600L
    }
}
