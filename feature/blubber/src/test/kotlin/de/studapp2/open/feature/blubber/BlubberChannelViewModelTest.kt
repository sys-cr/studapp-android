// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import de.studapp2.open.core.domain.AppAttribution
import de.studapp2.open.core.domain.HiddenAuthor
import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberContextType
import de.studapp2.open.core.domain.blubber.BlubberSyncTrigger
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.core.domain.blubber.BlubberTimelineRow
import de.studapp2.open.core.repository.BlubberCommentRepository
import de.studapp2.open.core.repository.BlubberOutboxRepository
import de.studapp2.open.core.repository.BlubberThreadRepository
import de.studapp2.open.core.repository.HiddenAuthorRepository
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.repository.UserRepository
import de.studapp2.open.data.sync.blubber.BlubberCommentEditor
import de.studapp2.open.data.sync.blubber.BlubberConversationService
import de.studapp2.open.data.sync.blubber.BlubberOutboxWorker
import de.studapp2.open.data.sync.blubber.BlubberSyncOutcome
import de.studapp2.open.data.sync.blubber.BlubberSyncService
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BlubberChannelViewModelTest {

    private val syncService = mockk<BlubberSyncService>(relaxed = true)
    private val outboxWorker = mockk<BlubberOutboxWorker>(relaxed = true)
    private val commentEditor = mockk<BlubberCommentEditor>(relaxed = true)
    private val conversationService = mockk<BlubberConversationService>(relaxed = true)
    private val threads = mockk<BlubberThreadRepository>(relaxed = true)
    private val comments = mockk<BlubberCommentRepository>(relaxed = true)
    private val outbox = mockk<BlubberOutboxRepository>(relaxed = true)
    private val organizations = mockk<OrganizationRepository>(relaxed = true)
    private val users = mockk<UserRepository>(relaxed = true)
    private val hiddenAuthors = mockk<HiddenAuthorRepository>(relaxed = true)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        coEvery { organizations.getOrganizationById(any()) } returns null
        coEvery { users.storedProfile(ORG) } returns profile("u-me")
        coEvery { users.fetchProfile(any(), any()) } returns null
        coEvery { comments.all(any(), any()) } returns emptyList()
        coEvery { outbox.allInThread(any(), any()) } returns emptyList()
        coEvery { hiddenAuthors.all(any()) } returns emptyList()
    }

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `without an institution support address reports go to the app's support`() = runTest {
        coEvery { threads.find(THREAD, ORG) } returns thread(isCommentable = true)

        val viewModel = opened()

        assertEquals(AppAttribution.SUPPORT_EMAIL, viewModel.state.value.reportTo?.address)
    }

    @Test
    fun `older messages can be asked for again after a request broke off`() = runTest {
        coEvery { threads.find(THREAD, ORG) } returns thread(isCommentable = true)
        val viewModel = opened()
        coEvery { syncService.syncChannel(any(), any(), BlubberSyncTrigger.LoadOlder) } throws
            CancellationException("gone")

        viewModel.loadOlder()

        assertEquals(false, viewModel.state.value.isLoadingOlder)
    }

    @Test
    fun `a message without a writable channel is not queued`() = runTest {
        coEvery { threads.find(THREAD, ORG) } returns thread(isCommentable = false)
        val viewModel = opened()
        viewModel.onDraftChange("Hallo")

        viewModel.send()

        coVerify(exactly = 0) { outboxWorker.enqueue(any(), any(), any(), any()) }
        assertEquals("Hallo", viewModel.draft.value)
    }

    @Test
    fun `a message in a writable channel is queued and the draft cleared`() = runTest {
        // Control for the tests around it: without it, "not queued" would also
        // pass for a channel that never loaded.
        coEvery { threads.find(THREAD, ORG) } returns thread(isCommentable = true)
        val viewModel = opened()
        viewModel.onDraftChange("Hallo")

        viewModel.send()

        coVerify(exactly = 1) { outboxWorker.enqueue(THREAD, ORG, any(), "Hallo") }
        assertEquals("", viewModel.draft.value)
    }

    @Test
    fun `a message that cannot be queued stays in the draft and is reported`() = runTest {
        coEvery { threads.find(THREAD, ORG) } returns thread(isCommentable = true)
        coEvery { outboxWorker.enqueue(any(), any(), any(), any()) } throws IllegalStateException("disk full")
        val viewModel = opened()
        viewModel.onDraftChange("Hallo")

        viewModel.send()

        assertEquals("Hallo", viewModel.draft.value)
        assertEquals(true, viewModel.state.value.sendFailed)
        viewModel.acknowledgeSendFailure()
        assertEquals(false, viewModel.state.value.sendFailed)
    }

    @Test
    fun `an edit in progress replaces the message instead of writing a new one`() = runTest {
        // The channel has to be open and writable: without open(), send()
        // returns early on "not writable" and the test would pass without the
        // edit path ever running.
        coEvery { threads.find(THREAD, ORG) } returns thread(isCommentable = true)
        val comment = comment()
        coEvery { commentEditor.edit(comment, "Doch nicht") } returns true
        val viewModel = opened()
        viewModel.beginEdit(comment)
        assertEquals("Ursprünglich", viewModel.draft.value)

        viewModel.onDraftChange("Doch nicht")
        viewModel.send()

        coVerify(exactly = 1) { commentEditor.edit(comment, "Doch nicht") }
        coVerify(exactly = 0) { outboxWorker.enqueue(any(), any(), any(), any()) }
        assertEquals(null, viewModel.editingComment.value)
        assertEquals(false, viewModel.state.value.editFailed)
    }

    @Test
    fun `a rejected edit is reported and nothing is queued`() = runTest {
        coEvery { threads.find(THREAD, ORG) } returns thread(isCommentable = true)
        val comment = comment()
        coEvery { commentEditor.edit(comment, any()) } returns false
        val viewModel = opened()
        viewModel.beginEdit(comment)
        viewModel.onDraftChange("Doch nicht")

        viewModel.send()

        assertEquals(true, viewModel.state.value.editFailed)
        coVerify(exactly = 0) { outboxWorker.enqueue(any(), any(), any(), any()) }
        // The text and the edit stay, so a second try needs no retyping.
        assertEquals("Doch nicht", viewModel.draft.value)
        assertEquals(comment, viewModel.editingComment.value)
    }

    @Test
    fun `cancelling an edit leaves the message alone`() = runTest {
        val viewModel = viewModel()
        viewModel.beginEdit(comment())

        viewModel.cancelEdit()

        assertEquals("", viewModel.draft.value)
        assertEquals(null, viewModel.editingComment.value)
    }

    @Test
    fun `opening an open channel again does not sync twice`() = runTest {
        // Rotation can re-run the screen effect: an open() again must not mean
        // a second sync, a second poll loop or a premature read marker.
        val viewModel = viewModel()

        viewModel.open()
        viewModel.open()
        viewModel.close()

        coVerify(exactly = 1) { syncService.syncChannel(THREAD, ORG, BlubberSyncTrigger.Open) }
    }

    @Test
    fun `a channel the server denies is not polled`() = runTest {
        coEvery { syncService.syncChannel(THREAD, ORG, any()) } returns BlubberSyncOutcome.Unavailable
        val viewModel = viewModel()

        viewModel.open()
        testScheduler.advanceTimeBy(10 * 60 * 1_000L)
        viewModel.close()

        assertEquals(true, viewModel.state.value.isUnavailable)
        coVerify(exactly = 0) { syncService.syncChannel(THREAD, ORG, BlubberSyncTrigger.Poll) }
    }

    @Test
    fun `a failed first load is reported until the server answers`() = runTest {
        coEvery { syncService.syncChannel(THREAD, ORG, any()) } returns BlubberSyncOutcome.Failed(null)
        val viewModel = opened()
        assertEquals(true, viewModel.state.value.loadFailed)

        coEvery { syncService.syncChannel(THREAD, ORG, any()) } returns BlubberSyncOutcome.Synced(0)
        viewModel.retryLoad()
        assertEquals(false, viewModel.state.value.loadFailed)
    }

    @Test
    fun `a channel left while it opens is not polled`() = runTest {
        val gate = CompletableDeferred<BlubberSyncOutcome>()
        coEvery { syncService.syncChannel(THREAD, ORG, any()) } coAnswers { gate.await() }
        val viewModel = viewModel()
        viewModel.open()
        viewModel.close()
        gate.complete(BlubberSyncOutcome.Synced(0))
        testScheduler.advanceTimeBy(10 * 60 * 1_000L)

        coVerify(exactly = 0) { syncService.syncChannel(THREAD, ORG, BlubberSyncTrigger.Poll) }
    }

    @Test
    fun `an open channel is polled only while it is visible`() = runTest {
        coEvery { syncService.syncChannel(THREAD, ORG, any()) } returns BlubberSyncOutcome.Synced(0)
        val viewModel = viewModel()
        viewModel.open()
        viewModel.pause()
        testScheduler.advanceTimeBy(10 * 60 * 1_000L)
        coVerify(exactly = 0) { syncService.syncChannel(THREAD, ORG, BlubberSyncTrigger.Poll) }

        viewModel.resume()
        testScheduler.advanceTimeBy(60 * 1_000L)
        viewModel.close()
        coVerify(atLeast = 1) { syncService.syncChannel(THREAD, ORG, BlubberSyncTrigger.Poll) }
    }

    @Test
    fun `hiding a person drops their messages and remembers them for this org`() = runTest {
        coEvery { threads.find(THREAD, ORG) } returns thread(isCommentable = true)
        val theirs = comment().copy(id = "c2", authorId = "u-other", authorName = "Andere Person")
        coEvery { comments.all(THREAD, ORG) } returns listOf(comment(), theirs)
        val viewModel = opened()
        assertEquals(2, viewModel.state.value.rows.count { it is BlubberTimelineRow.Comment })

        viewModel.hideAuthor(theirs)

        coVerify {
            hiddenAuthors.hide(match { it.authorId == "u-other" && it.orgId == ORG && it.name == "Andere Person" })
        }
        val shown = viewModel.state.value.rows.filterIsInstance<BlubberTimelineRow.Comment>().map { it.comment.id }
        assertEquals(listOf("c1"), shown)
    }

    @Test
    fun `people hidden earlier stay hidden when the channel opens`() = runTest {
        coEvery { hiddenAuthors.all(ORG) } returns listOf(HiddenAuthor(ORG, "u-other", "Andere Person", START))
        coEvery { comments.all(THREAD, ORG) } returns listOf(comment().copy(id = "c2", authorId = "u-other"))

        val viewModel = opened()

        assertEquals(emptyList<BlubberTimelineRow>(), viewModel.state.value.rows)
    }

    @Test
    fun `offline the stored profile says who writes`() = runTest {
        coEvery { threads.find(THREAD, ORG) } returns thread(isCommentable = true)
        val viewModel = opened()
        viewModel.onDraftChange("Hallo")

        viewModel.send()

        assertEquals("u-me", viewModel.state.value.currentUserId)
        coVerify(exactly = 1) { outboxWorker.enqueue(THREAD, ORG, "u-me", "Hallo") }
    }

    @Test
    fun `while nobody knows who is reading nothing is queued and nobody hidden`() = runTest {
        coEvery { users.storedProfile(ORG) } returns null
        coEvery { threads.find(THREAD, ORG) } returns thread(isCommentable = true)
        val viewModel = opened()
        viewModel.onDraftChange("Hallo")

        viewModel.send()
        viewModel.hideAuthor(comment())

        coVerify(exactly = 0) { outboxWorker.enqueue(any(), any(), any(), any()) }
        coVerify(exactly = 0) { hiddenAuthors.hide(any()) }
        assertEquals("Hallo", viewModel.draft.value)
        assertEquals(true, viewModel.state.value.sendFailed)
    }

    @Test
    fun `the reader is asked for again once the server answers`() = runTest {
        coEvery { users.storedProfile(ORG) } returns null
        coEvery { syncService.syncChannel(THREAD, ORG, any()) } returns BlubberSyncOutcome.Failed(null)
        val viewModel = opened()
        assertEquals("", viewModel.state.value.currentUserId)

        coEvery { users.fetchProfile(any(), any()) } returns profile("u-me")
        coEvery { syncService.syncChannel(THREAD, ORG, any()) } returns BlubberSyncOutcome.Synced(0)
        viewModel.retryLoad()

        assertEquals("u-me", viewModel.state.value.currentUserId)
    }

    @Test
    fun `deleting the message being edited ends the edit`() = runTest {
        coEvery { commentEditor.delete(any()) } returns true
        val viewModel = viewModel()
        viewModel.beginEdit(comment())

        viewModel.delete(comment())

        assertEquals(null, viewModel.editingComment.value)
        assertEquals("", viewModel.draft.value)
    }

    @Test
    fun `an edit gives back the message that was being written`() = runTest {
        coEvery { threads.find(THREAD, ORG) } returns thread(isCommentable = true)
        coEvery { commentEditor.edit(any(), any()) } returns true
        val viewModel = opened()
        viewModel.onDraftChange("Halb fertig")

        viewModel.beginEdit(comment())
        viewModel.cancelEdit()
        assertEquals("Halb fertig", viewModel.draft.value)

        viewModel.beginEdit(comment())
        viewModel.send()
        assertEquals("Halb fertig", viewModel.draft.value)
    }

    @Test
    fun `a hidden person does not come back in the search`() = runTest {
        coEvery { hiddenAuthors.all(any()) } returns listOf(HiddenAuthor(ORG, "u-hidden", "Verborgen", START))
        coEvery { syncService.searchComments(THREAD, ORG, "raum") } returns
            listOf(comment().copy(id = "c2", authorId = "u-hidden"), comment())
        val viewModel = opened()

        viewModel.search("raum")
        advanceUntilIdle()

        assertEquals(listOf("c1"), viewModel.searchResults.value?.map { it.id })
    }

    @Test
    fun `a channel opened before the list was read learns its name and input`() = runTest {
        coEvery { threads.find(THREAD, ORG) } returnsMany listOf(null, thread(isCommentable = true))
        coEvery { syncService.syncChannel(THREAD, ORG, any()) } returns BlubberSyncOutcome.Synced(0)
        coEvery { syncService.syncList(ORG, full = true) } returns BlubberSyncOutcome.Synced(1)

        val viewModel = opened()

        assertEquals("Kanal", viewModel.thread.value?.name)
        assertEquals(true, viewModel.canSend)
    }

    @Test
    fun `a channel the server allows again opens`() = runTest {
        coEvery { syncService.syncChannel(THREAD, ORG, any()) } returnsMany
            listOf(BlubberSyncOutcome.Unavailable, BlubberSyncOutcome.Synced(0))
        val viewModel = opened()
        assertEquals(true, viewModel.state.value.isUnavailable)

        viewModel.open()
        viewModel.close()

        assertEquals(false, viewModel.state.value.isUnavailable)
    }

    @Test
    fun `a second tap on the notifications waits for the first`() = runTest {
        val gate = CompletableDeferred<Unit>()
        coEvery { conversationService.setFollowed(any(), any(), any()) } coAnswers { gate.await() }
        val viewModel = viewModel()

        viewModel.toggleFollow()
        viewModel.toggleFollow()
        gate.complete(Unit)

        coVerify(exactly = 1) { conversationService.setFollowed(true, THREAD, ORG) }
        assertEquals(true, viewModel.state.value.isFollowed)
    }

    private fun profile(id: String) = UserProfile(
        id = id,
        username = id,
        fullName = id,
        firstName = id,
        lastName = id,
        email = null,
        avatarUrl = null,
        orgId = ORG,
    )

    /**
     * Opens the channel and stops its poll loop again: the loop never ends on
     * its own, and a test that waits for it to settle waits forever.
     */
    private fun opened(): BlubberChannelViewModel = viewModel().also {
        it.open()
        it.close()
    }

    private fun viewModel() = BlubberChannelViewModel(
        syncService = syncService,
        outboxWorker = outboxWorker,
        commentEditor = commentEditor,
        conversationService = conversationService,
        stores = BlubberStores(threads = threads, comments = comments, outbox = outbox),
        organizationRepository = organizations,
        userRepository = users,
        hiddenAuthors = hiddenAuthors,
        orgId = ORG,
        threadId = THREAD,
    )

    private fun thread(isCommentable: Boolean) = BlubberThread(
        id = THREAD,
        orgId = ORG,
        contextType = BlubberContextType.PUBLIC,
        contextId = null,
        name = "Kanal",
        bodyHtml = null,
        isCommentable = isCommentable,
        isWritable = false,
        isFollowed = false,
        latestActivity = START,
        mkdate = START,
        chdate = START,
    )

    private fun comment() = BlubberComment(
        id = "c1",
        orgId = ORG,
        threadId = THREAD,
        authorId = "u-me",
        authorName = "Ich",
        bodyHtml = "Ursprünglich",
        bodyPlain = "Ursprünglich",
        contentRaw = "Ursprünglich",
        isWritable = true,
        mkdate = START,
        chdate = START,
    )

    private companion object {
        const val ORG = "demo"
        const val THREAD = "t1"
        const val START = 1_750_000_000L
    }
}
