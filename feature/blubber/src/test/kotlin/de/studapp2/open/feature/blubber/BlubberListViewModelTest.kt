// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import de.studapp2.open.core.domain.HiddenAuthor
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberContextType
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.core.repository.BlubberCommentRepository
import de.studapp2.open.core.repository.BlubberOutboxRepository
import de.studapp2.open.core.repository.BlubberThreadRepository
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.repository.HiddenAuthorRepository
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.repository.UserRepository
import de.studapp2.open.data.sync.blubber.BlubberSyncOutcome
import de.studapp2.open.data.sync.blubber.BlubberSyncService
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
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
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BlubberListViewModelTest {

    private val syncService = mockk<BlubberSyncService>(relaxed = true)
    private val threads = mockk<BlubberThreadRepository>(relaxed = true)
    private val comments = mockk<BlubberCommentRepository>(relaxed = true)
    private val outbox = mockk<BlubberOutboxRepository>(relaxed = true)
    private val courses = mockk<CourseRepository>(relaxed = true)
    private val organizations = mockk<OrganizationRepository>(relaxed = true)
    private val users = mockk<UserRepository>(relaxed = true)
    private val hiddenAuthors = mockk<HiddenAuthorRepository>(relaxed = true)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        coEvery { syncService.syncList(any(), any()) } returns BlubberSyncOutcome.Synced(0)
        coEvery { syncService.unreadCount(any(), any(), any(), any()) } returns 0
        coEvery { syncService.newestVisibleComment(any(), any(), any()) } returns null
        coEvery { comments.window(any(), any(), any(), any()) } returns emptyList()
        coEvery { hiddenAuthors.all(any()) } returns emptyList()
        coEvery { users.storedProfile(any()) } returns null
        coEvery { users.fetchProfile(any(), any()) } returns null
    }

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `an institution without the chat says so instead of showing an empty list`() = runTest {
        coEvery { organizations.getOrganizationById(ORG) } returns organization(features = emptySet())

        val viewModel = started()

        assertEquals(BlubberListUiState.Unsupported, viewModel.state.value)
    }

    @Test
    fun `channels are grouped by kind with the institution-wide stream first`() = runTest {
        coEvery { organizations.getOrganizationById(ORG) } returns organization()
        coEvery { threads.all(ORG) } returns listOf(
            thread("course-1", BlubberContextType.COURSE, activity = 30),
            thread("public-2", BlubberContextType.PUBLIC, activity = 10),
            thread(BlubberThread.GLOBAL_STREAM_ID, BlubberContextType.PUBLIC, activity = 1),
            thread("private-1", BlubberContextType.PRIVATE, activity = 20),
        )

        val viewModel = started()

        val sections = (viewModel.state.value as BlubberListUiState.Loaded).sections
        assertEquals(
            listOf(BlubberContextType.PUBLIC, BlubberContextType.PRIVATE, BlubberContextType.COURSE),
            sections.map { it.contextType },
        )
        assertEquals(
            listOf(BlubberThread.GLOBAL_STREAM_ID, "public-2"),
            sections.first().items.map { it.thread.id },
        )
    }

    @Test
    fun `hidden people are left out of the unread count and the preview`() = runTest {
        coEvery { organizations.getOrganizationById(ORG) } returns organization()
        coEvery { threads.all(ORG) } returns listOf(thread("private-1", BlubberContextType.PRIVATE, activity = 1))
        coEvery { hiddenAuthors.all(ORG) } returns listOf(HiddenAuthor(ORG, "u-hidden", "Person", START))
        coEvery { syncService.unreadCount("private-1", ORG, any(), setOf("u-hidden")) } returns 1
        coEvery { syncService.newestVisibleComment("private-1", ORG, setOf("u-hidden")) } returns comment("Sichtbar")

        val viewModel = started()

        val item = (viewModel.state.value as BlubberListUiState.Loaded).sections.single().items.single()
        assertEquals(1, item.unreadCount)
        assertEquals("Sichtbar", item.previewText)
    }

    @Test
    fun `a failed first load is an error, not an empty list, and a refresh gets out of it`() = runTest {
        coEvery { organizations.getOrganizationById(ORG) } returns organization()
        coEvery { threads.all(ORG) } returns emptyList()
        coEvery { syncService.syncList(any(), any()) } returns BlubberSyncOutcome.Failed(null)
        val viewModel = started()
        assertEquals(BlubberListUiState.Error, viewModel.state.value)

        coEvery { syncService.syncList(any(), any()) } returns BlubberSyncOutcome.Synced(0)
        viewModel.refresh()
        assertEquals(BlubberListUiState.Loaded(emptyList()), viewModel.state.value)
    }

    @Test
    fun `stopping during the opening leaves nothing polling`() = runTest {
        val gate = CompletableDeferred<BlubberSyncOutcome>()
        coEvery { organizations.getOrganizationById(ORG) } returns organization()
        coEvery { syncService.syncList(any(), any()) } coAnswers { gate.await() }
        val viewModel = viewModel()
        viewModel.start()
        viewModel.stop()
        gate.complete(BlubberSyncOutcome.Synced(0))
        testScheduler.advanceTimeBy(HOUR_MILLIS)

        coVerify(exactly = 0) { syncService.syncList(any(), full = false) }
    }

    @Test
    fun `an interrupted opening starts over, a finished one only polls`() = runTest {
        val gate = CompletableDeferred<BlubberSyncOutcome>()
        coEvery { organizations.getOrganizationById(ORG) } returns organization()
        coEvery { syncService.syncList(any(), any()) } coAnswers { gate.await() }
        val viewModel = viewModel()
        viewModel.start()
        viewModel.stop()

        gate.complete(BlubberSyncOutcome.Synced(0))
        viewModel.resume()
        coVerify(exactly = 2) { syncService.syncList(any(), full = true) }

        viewModel.stop()
        viewModel.resume()
        testScheduler.advanceTimeBy(MINUTE_MILLIS)
        viewModel.stop()
        coVerify(exactly = 2) { syncService.syncList(any(), full = true) }
        coVerify(atLeast = 1) { syncService.syncList(any(), full = false) }
    }

    @Test
    fun `a short search term asks the server nothing`() = runTest {
        coEvery { organizations.getOrganizationById(ORG) } returns organization()
        coEvery { threads.all(ORG) } returns emptyList()

        val viewModel = viewModel()
        viewModel.search("ab")
        advanceUntilIdle()

        assertNull(viewModel.searchResults.value)
    }

    @Test
    fun `a channel returned twice by the paged search is listed once`() = runTest {
        // A repeated id is a duplicate LazyColumn key and crashes the result list.
        coEvery { organizations.getOrganizationById(ORG) } returns organization()
        coEvery { syncService.searchThreads(ORG, "Mathe") } returns listOf(
            thread("a", BlubberContextType.PUBLIC, activity = 1),
            thread("b", BlubberContextType.PUBLIC, activity = 2),
            thread("a", BlubberContextType.PUBLIC, activity = 1),
        )

        val viewModel = viewModel()
        viewModel.search("Mathe")
        advanceUntilIdle()

        assertEquals(listOf("a", "b"), viewModel.searchResults.value?.map { it.thread.id })
    }

    /**
     * Runs the opening sequence and stops the poll loop again: the loop never
     * ends on its own, and a test that waits for it to settle waits forever.
     */
    private fun started(): BlubberListViewModel = viewModel().also {
        it.start()
        it.stop()
    }

    private fun viewModel() = BlubberListViewModel(
        syncService = syncService,
        stores = BlubberStores(threads = threads, comments = comments, outbox = outbox),
        courseRepository = courses,
        organizationRepository = organizations,
        userRepository = users,
        hiddenAuthors = hiddenAuthors,
        orgId = ORG,
    )

    private fun organization(features: Set<String> = setOf("blubber")) = Organization(
        id = ORG,
        displayName = "Demo",
        shortTitle = "Demo",
        host = "demo.example.org",
        oauth2AuthorizeUrl = "",
        oauth2TokenUrl = "",
        oauth2ClientId = "",
        oauth2RedirectUri = "",
        iconUrl = null,
        webHomeUrl = null,
        features = features,
    )

    private fun thread(id: String, kind: BlubberContextType, activity: Long) = BlubberThread(
        id = id,
        orgId = ORG,
        contextType = kind,
        contextId = null,
        name = id,
        bodyHtml = null,
        isCommentable = true,
        isWritable = false,
        isFollowed = false,
        latestActivity = START + activity,
        mkdate = START,
        chdate = START,
    )

    private fun comment(text: String) = BlubberComment(
        id = "c1",
        orgId = ORG,
        threadId = "private-1",
        authorId = "u-other",
        authorName = "Jemand",
        bodyHtml = text,
        bodyPlain = text,
        contentRaw = text,
        isWritable = false,
        mkdate = START,
        chdate = START,
    )

    private companion object {
        const val ORG = "demo"
        const val START = 1_750_000_000L
        const val MINUTE_MILLIS = 60_000L
        const val HOUR_MILLIS = 3_600_000L
    }
}
