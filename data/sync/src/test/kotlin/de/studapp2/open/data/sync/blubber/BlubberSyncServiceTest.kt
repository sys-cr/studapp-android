// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.sync.blubber

import de.studapp2.open.core.domain.blubber.BlubberChannelSyncState
import de.studapp2.open.core.domain.blubber.BlubberRange
import de.studapp2.open.core.domain.blubber.BlubberRangeSet
import de.studapp2.open.core.domain.blubber.BlubberSyncTrigger
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.jsonapi.JsonApiErrorObject
import de.studapp2.open.data.jsonapi.JsonApiException
import de.studapp2.open.data.jsonapi.JsonApiResourceObject
import de.studapp2.open.data.jsonapi.ProblemNoticeScope
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class BlubberSyncServiceTest {
    private val client = mockk<JsonApiClient>()
    private val threads = FakeThreadRepository()
    private val comments = FakeCommentRepository()
    private val service = BlubberSyncService(client, threads, comments) { START + 1_000 }

    @Test
    fun `opening a channel stores the newest window`() = runTest {
        givenChannelPage(listOf(commentResource("c1", START), commentResource("c2", START + 10)))

        val outcome = service.syncChannel(THREAD, ORG, BlubberSyncTrigger.Open)

        assertEquals(BlubberSyncOutcome.Synced(2), outcome)
        assertEquals(listOf("c1", "c2"), comments.all(THREAD, ORG).map { it.id })
        assertEquals(true, threads.states[THREAD]?.historyExhausted)
    }

    @Test
    fun `a denied channel disappears from the local store`() = runTest {
        comments.upsertAll(listOf(comment("c1", START)))
        threads.upsertAll(listOf(privateThread()))
        coEvery { client.fetchPageWithIncluded(any(), any(), any()) } throws JsonApiException(403, emptyList())

        val outcome = service.syncChannel(THREAD, ORG, BlubberSyncTrigger.Open)

        assertEquals(BlubberSyncOutcome.Unavailable, outcome)
        assertTrue(comments.all(THREAD, ORG).isEmpty())
        assertNull(threads.find(THREAD, ORG))
    }

    @Test
    fun `only a poll tick keeps its failures to itself`() = runTest {
        val quiet = mutableListOf<Boolean>()
        coEvery { client.fetchPageWithIncluded(any(), any(), any()) } coAnswers {
            quiet += currentCoroutineContext()[ProblemNoticeScope] != null
            throw JsonApiException(500, emptyList())
        }
        coEvery { client.fetchAllWithIncluded(any(), any(), any()) } coAnswers {
            quiet += currentCoroutineContext()[ProblemNoticeScope] != null
            throw JsonApiException(500, emptyList())
        }

        service.syncChannel(THREAD, ORG, BlubberSyncTrigger.Open)
        service.syncList(ORG, full = true)
        assertEquals(listOf(false, false), quiet)

        quiet.clear()
        service.syncChannel(THREAD, ORG, BlubberSyncTrigger.Poll)
        service.syncList(ORG, full = false)
        assertTrue(quiet.isNotEmpty() && quiet.all { it }, "$quiet")
    }

    @Test
    fun `a server failure leaves the local store untouched`() = runTest {
        comments.upsertAll(listOf(comment("c1", START)))
        coEvery { client.fetchPageWithIncluded(any(), any(), any()) } throws JsonApiException(500, emptyList())

        val outcome = service.syncChannel(THREAD, ORG, BlubberSyncTrigger.Open)

        assertEquals(BlubberSyncOutcome.Failed(500), outcome)
        assertEquals(listOf("c1"), comments.all(THREAD, ORG).map { it.id })
    }

    @Test
    fun `without a network a channel sync fails quietly instead of crashing`() = runTest {
        comments.upsertAll(listOf(comment("c1", START)))
        coEvery { client.fetchPageWithIncluded(any(), any(), any()) } throws SocketTimeoutException("timeout")

        val outcome = service.syncChannel(THREAD, ORG, BlubberSyncTrigger.Open)

        assertEquals(BlubberSyncOutcome.Failed(null), outcome)
        assertEquals(listOf("c1"), comments.all(THREAD, ORG).map { it.id })
    }

    @Test
    fun `without a network a list sync fails quietly instead of crashing`() = runTest {
        coEvery { client.fetchAllWithIncluded(any(), any(), any()) } throws UnknownHostException("offline")

        assertEquals(BlubberSyncOutcome.Failed(null), service.syncList(ORG, full = true))
    }

    @Test
    fun `an unexpected failure releases a caller waiting on the same run`() = runTest {
        val gate = CompletableDeferred<Unit>()
        coEvery { client.fetchAllWithIncluded(any(), any(), any()) } coAnswers {
            gate.await()
            error("decoder bug")
        }
        val first = async { runCatching { service.syncList(ORG, full = true) } }
        runCurrent()
        val second = async { runCatching { service.syncList(ORG, full = true) } }
        runCurrent()
        gate.complete(Unit)

        // A joined caller that waits forever makes this time out.
        val results = withTimeout(5_000) { listOf(first.await(), second.await()) }
        assertTrue(results.all { it.isFailure })
    }

    @Test
    fun `a caller joins only a run that asks for the same`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val filters = mutableListOf<String?>()
        threads.setSyncState(
            BlubberChannelSyncState(ranges = BlubberRangeSet().insert(BlubberRange(START, START + 60))),
            THREAD,
            ORG,
        )
        coEvery { client.fetchPageWithIncluded(any(), any(), any()) } coAnswers {
            filters += thirdArg<Map<String, String>>().keys.firstOrNull { it.startsWith("filter") }
            gate.await()
            listOf(commentResource("c${filters.size}", START + 60)) to emptyIncluded()
        }

        val polls = List(2) { async { service.syncChannel(THREAD, ORG, BlubberSyncTrigger.Poll) } }
        runCurrent()
        val older = async { service.syncChannel(THREAD, ORG, BlubberSyncTrigger.LoadOlder) }
        runCurrent()
        assertEquals(listOf<String?>("filter[since]"), filters, "one run at a time")
        gate.complete(Unit)

        assertEquals(List(2) { BlubberSyncOutcome.Synced(1) }, polls.map { it.await() })
        assertEquals(BlubberSyncOutcome.Synced(1), older.await())
        assertEquals(listOf<String?>("filter[since]", "filter[before]"), filters)
    }

    @Test
    fun `a caller does not inherit the cancellation of the run it joined`() = runTest {
        var requests = 0
        coEvery { client.fetchPageWithIncluded(any(), any(), any()) } coAnswers {
            if (++requests == 1) awaitCancellation()
            listOf(commentResource("c1", START)) to emptyIncluded()
        }
        val owner = launch { service.syncChannel(THREAD, ORG, BlubberSyncTrigger.Open) }
        runCurrent()
        val joined = async { runCatching { service.syncChannel(THREAD, ORG, BlubberSyncTrigger.Open) } }
        runCurrent()
        owner.cancel()

        assertEquals(BlubberSyncOutcome.Synced(1), joined.await().getOrThrow())
        assertEquals(2, requests)
    }

    @Test
    fun `a refused sort order turns the channel into a forward-only one`() = runTest {
        coEvery { client.fetchPageWithIncluded(any(), any(), any()) } throws JsonApiException(
            400,
            listOf(JsonApiErrorObject(title = "Bad request", detail = "sort parameter is not allowed")),
        )

        val outcome = service.syncChannel(THREAD, ORG, BlubberSyncTrigger.Open)

        assertEquals(BlubberSyncOutcome.Synced(0), outcome)
        assertEquals(START + 1_000, threads.states[THREAD]?.sinceInstallAnchor)
    }

    @Test
    fun `a full list run replaces what the server no longer lists`() = runTest {
        coEvery { client.fetchAllWithIncluded(any(), any(), any()) } returns
            (listOf(threadResource("t2")) to emptyIncluded())
        threads.upsertAll(listOf(privateThread()))

        val outcome = service.syncList(ORG, full = true)

        assertEquals(BlubberSyncOutcome.Synced(1), outcome)
        assertEquals(listOf("t2"), threads.all(ORG).map { it.id })
        assertEquals(1, threads.reconciled)
    }

    @Test
    fun `a delta list run keeps what it did not ask about`() = runTest {
        threads.upsertAll(listOf(privateThread()))
        coEvery { client.fetchAllWithIncluded(any(), any(), any()) } returns
            (listOf(threadResource("t2")) to emptyIncluded())

        service.syncList(ORG, full = false)

        assertEquals(setOf(THREAD, "t2"), threads.all(ORG).map { it.id }.toSet())
        assertEquals(0, threads.reconciled)
    }

    @Test
    fun `the read marker moves to the newest stored message`() = runTest {
        threads.upsertAll(listOf(privateThread()))
        comments.upsertAll(listOf(comment("c1", START), comment("c2", START + 10)))

        service.markVisited(THREAD, ORG)

        assertEquals(START + 10, threads.find(THREAD, ORG)?.localVisitedAt)
        assertEquals(0, service.unreadCount(THREAD, ORG, currentUserId = "u-me"))
    }

    @Test
    fun `before the first visit the server's own count stands in`() = runTest {
        threads.upsertAll(listOf(privateThread().copy(serverUnseenCount = 7)))
        assertEquals(7, service.unreadCount(THREAD, ORG, currentUserId = "u-me"))
    }

    @Test
    fun `messages of hidden people count neither as unread nor as preview`() = runTest {
        threads.upsertAll(listOf(privateThread().copy(localVisitedAt = START)))
        comments.upsertAll(
            listOf(
                comment("c1", START + 10),
                comment("c2", START + 20).copy(authorId = "u-hidden", bodyPlain = "Versteckt"),
            ),
        )
        val hidden = setOf("u-hidden")

        assertEquals(2, service.unreadCount(THREAD, ORG, currentUserId = "u-me"))
        assertEquals(1, service.unreadCount(THREAD, ORG, currentUserId = "u-me", hiddenAuthorIds = hidden))
        assertEquals("c2", service.newestVisibleComment(THREAD, ORG)?.id)
        assertEquals("c1", service.newestVisibleComment(THREAD, ORG, hidden)?.id)
    }

    @Test
    fun `a channel with only hidden people's messages has nothing unread`() = runTest {
        threads.upsertAll(listOf(privateThread().copy(localVisitedAt = START)))
        comments.upsertAll(listOf(comment("c1", START + 10).copy(authorId = "u-hidden")))

        assertTrue(service.hasUnread(ORG, currentUserId = "u-me"))
        assertEquals(false, service.hasUnread(ORG, currentUserId = "u-me", hiddenAuthorIds = setOf("u-hidden")))
        assertNull(service.newestVisibleComment(THREAD, ORG, setOf("u-hidden")))
    }

    @Test
    fun `closing a channel drops history beyond the retention limit`() = runTest {
        threads.upsertAll(listOf(privateThread()))
        threads.setSyncState(
            BlubberChannelSyncState(ranges = BlubberRangeSet().insert(BlubberRange(START, START + 60))),
            THREAD,
            ORG,
        )
        comments.upsertAll((1..60).map { comment("c$it", START + it) })

        service.closeChannel(THREAD, ORG)

        assertEquals(50, comments.all(THREAD, ORG).size)
    }

    private fun givenChannelPage(page: List<JsonApiResourceObject>) {
        coEvery { client.fetchPageWithIncluded(any(), any(), any()) } returns (page to emptyIncluded())
    }

    private fun privateThread() = de.studapp2.open.core.domain.blubber.BlubberThread(
        id = THREAD,
        orgId = ORG,
        contextType = de.studapp2.open.core.domain.blubber.BlubberContextType.PRIVATE,
        contextId = null,
        name = "Kanal",
        bodyHtml = null,
        isCommentable = true,
        isWritable = false,
        isFollowed = false,
        latestActivity = START,
        mkdate = START,
        chdate = START,
    )

    private fun comment(id: String, mkdate: Long) = de.studapp2.open.core.domain.blubber.BlubberComment(
        id = id,
        orgId = ORG,
        threadId = THREAD,
        authorId = "u-other",
        authorName = "Jemand",
        bodyHtml = "Text",
        bodyPlain = "Text",
        contentRaw = "Text",
        isWritable = false,
        mkdate = mkdate,
        chdate = mkdate,
    )
}
