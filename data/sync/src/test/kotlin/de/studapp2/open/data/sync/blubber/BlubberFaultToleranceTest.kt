// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.sync.blubber

import de.studapp2.open.core.domain.blubber.BlubberChannelSyncState
import de.studapp2.open.core.domain.blubber.BlubberChatCreation
import de.studapp2.open.core.domain.blubber.BlubberChatPerson
import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberContextType
import de.studapp2.open.core.domain.blubber.BlubberOutboxState
import de.studapp2.open.core.domain.blubber.BlubberPrivateChatDraft
import de.studapp2.open.core.domain.blubber.BlubberSyncTrigger
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.testing.FaultyServer
import de.studapp2.open.data.testing.TransportFault
import de.studapp2.open.data.testing.assertCancellationPropagates
import de.studapp2.open.data.testing.assertSurvives
import de.studapp2.open.data.testing.thrownUnder
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

/**
 * Every Blubber entry point against every [TransportFault]. The invariant is
 * the same for all of them: nothing but cancellation escapes a method that
 * promises a result, the local store looks exactly as before, and no queued
 * message is left in `Sending`.
 *
 * The happy-path tests next door cannot see an unreadable 200 escaping the
 * sync service's `JsonApiException`/`IOException` catches – which is exactly
 * where it would crash the channel screen.
 */
class BlubberFaultToleranceTest {
    private val threads = FakeThreadRepository()
    private val comments = FakeCommentRepository()
    private val drafts = FakeDraftRepository()
    private val outbox = FakeOutboxRepository()

    private data class Snapshot(
        val threads: Map<String, BlubberThread>,
        val states: Map<String, BlubberChannelSyncState>,
        val comments: Map<String, BlubberComment>,
    )

    private fun snapshot() = Snapshot(threads.threads.toMap(), threads.states.toMap(), comments.stored.toMap())

    @BeforeEach
    fun seed() = runTest {
        threads.upsertAll(listOf(thread()))
        threads.setSyncState(BlubberChannelSyncState(), THREAD, ORG)
        comments.upsertAll(listOf(comment("c1", START), comment("c2", START + 10)))
    }

    // MARK: sync service

    @ParameterizedTest
    @EnumSource(TransportFault::class)
    fun `a channel sync reports the failure and leaves the channel as it was`(fault: TransportFault) = runTest {
        val server = FaultyServer(fault)
        val service = BlubberSyncService(server.client(), threads, comments) { START + 1_000 }
        val before = snapshot()

        for (trigger in listOf(BlubberSyncTrigger.Open, BlubberSyncTrigger.Poll, BlubberSyncTrigger.LoadOlder)) {
            val outcome = assertSurvives(fault) { service.syncChannel(THREAD, ORG, trigger) }
            if (outcome !is BlubberSyncOutcome.Synced) {
                assertTrue(outcome is BlubberSyncOutcome.Failed, "$trigger under $fault gave $outcome")
            }
        }

        assertTrue(server.faulted > 0, "$fault never reached the server")
        assertEquals(before, snapshot(), "the store changed under $fault")
    }

    @ParameterizedTest
    @EnumSource(TransportFault::class)
    fun `a list sync never reconciles the channels away`(fault: TransportFault) = runTest {
        val service = BlubberSyncService(FaultyServer(fault).client(), threads, comments) { START + 1_000 }
        val before = snapshot()

        for (full in listOf(true, false)) {
            val outcome = assertSurvives(fault) { service.syncList(ORG, full) }
            assertTrue(outcome is BlubberSyncOutcome.Failed, "full=$full under $fault gave $outcome")
        }

        assertEquals(0, threads.reconciled)
        assertEquals(before, snapshot())
    }

    @ParameterizedTest
    @EnumSource(TransportFault::class)
    fun `a failed search is an empty result`(fault: TransportFault) = runTest {
        val service = BlubberSyncService(FaultyServer(fault).client(), threads, comments) { START + 1_000 }

        assertTrue(assertSurvives(fault) { service.searchThreads(ORG, "x") }.isEmpty())
        assertTrue(assertSurvives(fault) { service.searchComments(THREAD, ORG, "x") }.isEmpty())
    }

    // MARK: outbox

    @ParameterizedTest
    @EnumSource(TransportFault::class)
    fun `an undelivered message stays queued and is never left in Sending`(fault: TransportFault) = runTest {
        val worker = BlubberOutboxWorker(FaultyServer(fault).client(), outbox, comments, now = { START }) { 0.5 }
        val first = worker.enqueue(THREAD, ORG, authorId = FaultyServer.DEFAULT_USER_ID, content = "Hallo")

        assertSurvives(fault) { worker.drain(ORG) }
        // The retry path first checks the channel for an earlier delivery.
        worker.retry(first.id, ORG)
        assertSurvives(fault) { worker.drain(ORG) }

        val stored = outbox.items[first.id]
        assertNotNull(stored, "the message was lost under $fault")
        assertFalse(stored!!.state is BlubberOutboxState.Sending, "left in Sending under $fault")
        assertTrue(stored.attempt > 0, "no failed attempt recorded under $fault")
        assertEquals(setOf("c1", "c2"), comments.stored.keys)
    }

    // MARK: conversations

    @ParameterizedTest
    @EnumSource(TransportFault::class)
    fun `a private chat that could not be started keeps its draft`(fault: TransportFault) = runTest {
        val service = BlubberConversationService(FaultyServer(fault).client(), threads, comments, drafts)
        val draft = BlubberPrivateChatDraft(participants = listOf(LENA), message = "Hallo")
        val before = snapshot()

        val result = assertSurvives(fault) { service.startPrivateChat(draft, ORG) }

        // Kept unless the server certainly created nothing.
        val creation = BlubberChatCreation("Hallo", knownThreadIds = setOf(THREAD)).takeUnless { fault in NOT_CREATED }
        val kept = draft.copy(creation = creation)
        assertEquals(BlubberStartResult.Incomplete(kept, fault.status?.takeIf { it >= 400 }), result)
        assertEquals(before, snapshot())
    }

    @ParameterizedTest
    @EnumSource(TransportFault::class)
    fun `a failed leave or follow changes nothing locally`(fault: TransportFault) = runTest {
        // Callers wrap these in suspendCatching, so throwing is their contract –
        // but only after the server said yes may the local store follow.
        val service = BlubberConversationService(FaultyServer(fault).client(), threads, comments, drafts)
        val before = snapshot()

        assertNotNull(thrownUnder(fault) { service.participants(THREAD, ORG) })
        if (fault.acceptedByServer) return@runTest // A write Stud.IP confirmed is done; nothing to roll back.
        assertNotNull(thrownUnder(fault) { service.leave(THREAD, ORG, "u-me") })
        assertNotNull(thrownUnder(fault) { service.setFollowed(true, THREAD, ORG) })
        assertNotNull(thrownUnder(fault) { service.addParticipants(listOf("u2"), THREAD) })

        assertEquals(before, snapshot())
    }

    @ParameterizedTest
    @EnumSource(TransportFault::class)
    fun `a refused edit or delete puts the message back`(fault: TransportFault) = runTest {
        val editor = BlubberCommentEditor(FaultyServer(fault).client(), comments) { START + 1_000 }
        val before = snapshot()
        val own = comments.stored.getValue("c1")

        assertEquals(fault.acceptedByServer, assertSurvives(fault) { editor.edit(own, "Neu") })
        assertEquals(fault.acceptedByServer, assertSurvives(fault) { editor.delete(own) })

        if (!fault.acceptedByServer) assertEquals(before, snapshot())
    }

    // MARK: cancellation

    @Test
    fun `an edit or delete cut off before its answer puts the message back`() = runTest {
        val own = comments.stored.getValue("c1")
        val before = snapshot()

        assertCancellationPropagates { client -> BlubberCommentEditor(client, comments).edit(own, "Neu") }
        assertCancellationPropagates { client -> BlubberCommentEditor(client, comments).delete(own) }

        assertEquals(before, snapshot())
    }

    @Test
    fun `a cancelled channel sync is not reported as a failure`() = runTest {
        assertCancellationPropagates { client ->
            BlubberSyncService(client, threads, comments) { START }.syncChannel(THREAD, ORG, BlubberSyncTrigger.Open)
        }
        assertCancellationPropagates { client -> BlubberSyncService(client, threads, comments).syncList(ORG, true) }
    }

    @Test
    fun `a cancelled delivery is recovered by the next drain`() = runTest {
        val queued = BlubberOutboxWorker(mockk<JsonApiClient>(), outbox, comments, now = { START })
            .enqueue(THREAD, ORG, authorId = FaultyServer.DEFAULT_USER_ID, content = "Hallo")

        assertCancellationPropagates { client ->
            BlubberOutboxWorker(client, outbox, comments, now = { START }).drain(ORG)
        }
        // Process death or a closed screen: the next drain must not find it stuck.
        BlubberOutboxWorker(FaultyServer(TransportFault.OFFLINE).client(), outbox, comments, now = { START })
            .drain(ORG)

        assertFalse(outbox.items.getValue(queued.id).state is BlubberOutboxState.Sending)
    }

    @Test
    fun `a cancelled chat start is not turned into an incomplete draft`() = runTest {
        assertCancellationPropagates { client ->
            BlubberConversationService(client, threads, comments, drafts)
                .startPrivateChat(BlubberPrivateChatDraft(participants = listOf(LENA), message = "Hallo"), ORG)
        }
    }

    private fun thread() = BlubberThread(
        id = THREAD,
        orgId = ORG,
        contextType = BlubberContextType.PRIVATE,
        contextId = null,
        name = "Kanal",
        bodyHtml = null,
        isCommentable = true,
        isWritable = true,
        isFollowed = false,
        latestActivity = START,
        mkdate = START,
        chdate = START,
    )

    private fun comment(id: String, mkdate: Long) = BlubberComment(
        id = id,
        orgId = ORG,
        threadId = THREAD,
        authorId = "u-me",
        authorName = "Ich",
        bodyHtml = "Text",
        bodyPlain = "Text",
        contentRaw = "Text",
        isWritable = true,
        mkdate = mkdate,
        chdate = mkdate,
    )
}

private val LENA = BlubberChatPerson("u2", "Lena Testfeld")

/** The faults after which the server certainly holds no new channel. */
private val NOT_CREATED = setOf(
    TransportFault.OFFLINE,
    TransportFault.TLS_FAILURE,
    TransportFault.HUGE_RETRY_AFTER_429,
    TransportFault.UNAUTHORIZED_401,
)
