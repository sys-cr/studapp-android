// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.forum

import de.studapp2.open.core.domain.HiddenAuthor
import de.studapp2.open.core.domain.forum.ForumDiscussion
import de.studapp2.open.core.repository.ForumDiscussionRepository
import de.studapp2.open.core.repository.ForumPostingRepository
import de.studapp2.open.core.repository.HiddenAuthorRepository
import de.studapp2.open.data.sync.forum.ForumSyncResult
import de.studapp2.open.data.sync.forum.ForumSyncService
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ForumListViewModelTest {

    private val syncService = mockk<ForumSyncService>()
    private val discussions = mockk<ForumDiscussionRepository>()
    private val postings = mockk<ForumPostingRepository>()
    private val hiddenAuthors = mockk<HiddenAuthorRepository>()
    private val viewModel by lazy {
        ForumListViewModel(syncService, ForumStores(discussions, postings), hiddenAuthors, ORG, COURSE)
    }

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        coEvery { hiddenAuthors.all(ORG) } returns emptyList()
        coEvery { postings.countsBy(any(), ORG) } returns emptyMap()
        given(ForumSyncResult.Synced)
    }

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `stored threads show while the server is asked`() {
        val answer = CompletableDeferred<ForumSyncResult>()
        coEvery { syncService.syncDiscussions(COURSE, ORG) } coAnswers { answer.await() }
        coEvery { discussions.ofCourse(COURSE, ORG) } returns listOf(discussion())

        viewModel.load()

        assertEquals(listOf(THREAD), shown())
        assertTrue(viewModel.state.value.isRefreshing)
        answer.complete(ForumSyncResult.Synced)
        assertEquals(false, viewModel.state.value.isRefreshing)
        coVerify(exactly = 1) { syncService.syncDiscussions(COURSE, ORG) }
    }

    @Test
    fun `refreshes asked for while loading are followed by exactly one more`() {
        val answer = CompletableDeferred<ForumSyncResult>()
        coEvery { syncService.syncDiscussions(COURSE, ORG) } coAnswers { answer.await() }

        repeat(3) { viewModel.load() }
        coVerify(exactly = 1) { syncService.syncDiscussions(COURSE, ORG) }
        answer.complete(ForumSyncResult.Synced)

        coVerify(exactly = 2) { syncService.syncDiscussions(COURSE, ORG) }
        assertEquals(false, viewModel.state.value.isRefreshing)
    }

    @Test
    fun `a denied and a missing route lead to the website, even with threads stored`() {
        listOf(ForumSyncResult.Denied, ForumSyncResult.Missing).forEach { result ->
            given(result, discussion())
            viewModel.load()
            assertEquals(ForumListContent.WebFallback, viewModel.state.value.content, "$result")
            // Searching in a forum that is not there does not bring the list back.
            viewModel.onSearchChange("x")
            assertEquals(ForumListContent.WebFallback, viewModel.state.value.content, "$result")
        }
        given(ForumSyncResult.Synced, discussion())
        viewModel.onSearchChange("")
        viewModel.load()
        assertEquals(listOf(THREAD), shown())
    }

    @Test
    fun `without an answer the stored threads stay and say so`() {
        given(ForumSyncResult.Failed, discussion())
        viewModel.load()
        assertTrue((viewModel.state.value.content as ForumListContent.Threads).isStale)

        given(ForumSyncResult.Failed)
        viewModel.load()
        assertEquals(ForumListContent.Error, viewModel.state.value.content)
    }

    @Test
    fun `pinned threads stay on top in either order`() {
        given(
            ForumSyncResult.Synced,
            discussion("quiet").copy(recentActivity = null, chdate = 5, mkdate = 9),
            discussion("busy").copy(recentActivity = 50, mkdate = 2),
            discussion("pinned").copy(isSticky = true, recentActivity = 1, mkdate = 1),
        )
        viewModel.load()
        assertEquals(listOf("pinned", "busy", "quiet"), shown())

        viewModel.onSortChange(ForumSort.Created)
        assertEquals(listOf("pinned", "quiet", "busy"), shown())
    }

    @Test
    fun `each way to an empty list has its own words`() {
        viewModel.load()
        assertEquals(ForumListEmpty.NoThreads, empty())

        given(ForumSyncResult.Synced, discussion(title = "Frage zu Blatt 3"))
        viewModel.load()
        viewModel.onSearchChange(" BLATT ")
        assertNull(empty())
        viewModel.onSearchChange("beispiel")
        assertNull(empty())
        viewModel.onSearchChange("Klausur")
        assertEquals(ForumListEmpty.NoMatches, empty())
        viewModel.onSearchChange("")
        viewModel.onOnlyUnreadChange(true)
        assertEquals(ForumListEmpty.NothingUnread, empty())
        viewModel.onOnlyUnreadChange(false)
        assertEquals(listOf(THREAD), shown())
    }

    @Test
    fun `threads of hidden people are left out until they are shown again`() {
        given(ForumSyncResult.Synced, discussion("mine").copy(authorId = null), discussion("theirs"))
        coEvery { hiddenAuthors.all(ORG) } returns listOf(HiddenAuthor(ORG, "u1", "Kim", 1))
        viewModel.load()
        assertEquals(listOf("mine"), shown())

        given(ForumSyncResult.Synced, discussion("theirs"))
        viewModel.load()
        assertEquals(ForumListEmpty.OnlyHidden, empty())

        coEvery { hiddenAuthors.all(ORG) } returns emptyList()
        viewModel.load()
        assertEquals(listOf("theirs"), shown())
    }

    @Test
    fun `stored postings of hidden people do not count, neither as unread`() {
        coEvery { hiddenAuthors.all(ORG) } returns listOf(HiddenAuthor(ORG, "u2", "Alex", 1))
        coEvery { postings.countsBy(setOf("u2"), ORG) } returns mapOf("a" to 2, "b" to 9)
        given(
            ForumSyncResult.Synced,
            discussion("a").copy(postingsCount = 5, unreadCount = 4),
            discussion("b").copy(postingsCount = 3, unreadCount = 1),
        )
        viewModel.load()

        val counts = (viewModel.state.value.content as ForumListContent.Threads).threads
            .associate { it.thread.id to (it.postingsCount to it.unreadCount) }
        assertEquals(mapOf("a" to (3 to 3), "b" to (0 to 0)), counts)
        viewModel.onOnlyUnreadChange(true)
        assertEquals(listOf("a"), shown())
    }

    @Test
    fun `nothing stored shows loading until the server answers`() {
        val answer = CompletableDeferred<ForumSyncResult>()
        coEvery { syncService.syncDiscussions(COURSE, ORG) } coAnswers { answer.await() }
        coEvery { discussions.ofCourse(COURSE, ORG) } returns emptyList()

        viewModel.load()

        assertEquals(ForumListContent.Loading, viewModel.state.value.content)
        answer.complete(ForumSyncResult.Synced)
        assertEquals(ForumListEmpty.NoThreads, empty())
    }

    @Test
    fun `a thread without a known author is found by its title only`() {
        given(ForumSyncResult.Synced, discussion().copy(authorId = null, authorName = null))
        viewModel.load()
        viewModel.onSearchChange("Kim")
        assertEquals(ForumListEmpty.NoMatches, empty())
        viewModel.onSearchChange("Thema")
        assertEquals(listOf(THREAD), shown())
    }

    private fun given(result: ForumSyncResult, vararg stored: ForumDiscussion) {
        coEvery { syncService.syncDiscussions(COURSE, ORG) } returns result
        coEvery { discussions.ofCourse(COURSE, ORG) } returns stored.toList()
    }

    private fun shown() = (viewModel.state.value.content as ForumListContent.Threads).threads.map { it.thread.id }

    private fun empty() = (viewModel.state.value.content as ForumListContent.Threads).empty
}
