// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.forum

import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.HiddenAuthor
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.core.domain.forum.ForumDiscussion
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.repository.ForumDiscussionRepository
import de.studapp2.open.core.repository.ForumPostingRepository
import de.studapp2.open.core.repository.HiddenAuthorRepository
import de.studapp2.open.core.repository.SemesterRepository
import de.studapp2.open.data.sync.forum.ForumSyncResult
import de.studapp2.open.data.sync.forum.ForumSyncService
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ForumOverviewViewModelTest {

    private val syncService = mockk<ForumSyncService>()
    private val discussions = mockk<ForumDiscussionRepository>()
    private val postings = mockk<ForumPostingRepository>()
    private val hiddenAuthors = mockk<HiddenAuthorRepository>()
    private val courses = mockk<CourseRepository>()
    private val semesters = mockk<SemesterRepository>()
    private val viewModel by lazy {
        ForumOverviewViewModel(
            syncService,
            ForumStores(discussions, postings),
            ForumCourses(courses, semesters),
            hiddenAuthors,
            ORG,
        )
    }

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        every { semesters.getVisibleSemesters(ORG) } returns
            flowOf(listOf(semester("old", false), semester("now", true)))
        every { courses.getCoursesForSemester("now", ORG) } returns flowOf(listOf(course("a"), course("b")))
        every { courses.getStudyGroups(ORG) } returns flowOf(listOf(course("b"), course("group")))
        coEvery { hiddenAuthors.all(ORG) } returns emptyList()
        coEvery { postings.countsBy(any(), ORG) } returns emptyMap()
        listOf("a", "b", "group").forEach { given(it, ForumSyncResult.Synced) }
    }

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `threads of the current courses and study groups mix by activity`() {
        given("a", ForumSyncResult.Synced, thread("old").copy(recentActivity = 1, isSticky = true))
        given("b", ForumSyncResult.Synced, thread("new").copy(recentActivity = 9))
        given("group", ForumSyncResult.Synced, thread("mid").copy(recentActivity = 5))

        viewModel.load()

        assertEquals(listOf("new", "mid", "old"), shown())
        assertEquals("Kurs b", content().threads.first().courseTitle)
        listOf("a", "b", "group").forEach { id ->
            coVerify(exactly = 1) { syncService.syncMarkedDiscussions(id, ORG) }
        }
    }

    @Test
    fun `the home widget asks again after a while, or for the course of the opened thread`() {
        given("a", ForumSyncResult.Synced, thread("d1"))
        viewModel.appearAsWidget()
        viewModel.appearAsWidget()
        assertEquals(listOf("d1"), shown())
        listOf("a", "b", "group").forEach { asked(it, times = 1) }

        viewModel.willOpen("a")
        viewModel.appearAsWidget()
        asked("a", times = 2)
        asked("b", times = 1)

        viewModel.appearAsWidget(nowMillis = System.currentTimeMillis() + 600_000)
        asked("a", times = 3)
        asked("b", times = 2)
    }

    @Test
    fun `the home widget asks again at once when a course did not answer`() {
        given("a", ForumSyncResult.Failed)
        viewModel.appearAsWidget()
        viewModel.appearAsWidget()
        asked("b", times = 2)
    }

    private fun asked(courseId: String, times: Int) =
        coVerify(exactly = times) { syncService.syncMarkedDiscussions(courseId, ORG) }

    @Test
    fun `stored threads show while the courses are asked`() {
        val answer = CompletableDeferred<ForumSyncResult>()
        given("a", ForumSyncResult.Synced, thread("d1"))
        coEvery { syncService.syncMarkedDiscussions("b", ORG) } coAnswers { answer.await() }

        viewModel.load()

        assertEquals(listOf("d1"), shown())
        assertTrue(viewModel.state.value.isRefreshing)
        answer.complete(ForumSyncResult.Synced)
        assertEquals(false, viewModel.state.value.isRefreshing)
    }

    @Test
    fun `scope, search and filter narrow the list, each with its own words when empty`() {
        given(
            "a",
            ForumSyncResult.Synced,
            thread("mine").copy(isMine = true),
            thread("subscribed").copy(isSubscribed = true, unreadCount = 1),
        )
        viewModel.load()

        viewModel.onScopeChange(ForumScope.Mine)
        assertEquals(listOf("mine"), shown())
        viewModel.onOnlyUnreadChange(true)
        assertEquals(ForumOverviewEmpty.NothingUnread, content().empty)
        viewModel.onScopeChange(ForumScope.Subscribed)
        assertEquals(listOf("subscribed"), shown())
        viewModel.onSearchChange("kurs A")
        assertEquals(listOf("subscribed"), shown())
        viewModel.onSearchChange("nirgends")
        assertEquals(ForumOverviewEmpty.NoMatches, content().empty)

        given("a", ForumSyncResult.Synced, thread("other"))
        viewModel.load()
        assertEquals(ForumOverviewEmpty.NothingSubscribed, content().empty)
        viewModel.onScopeChange(ForumScope.Mine)
        assertEquals(ForumOverviewEmpty.NothingMine, content().empty)
        given("a", ForumSyncResult.Synced)
        viewModel.load()
        assertEquals(ForumOverviewEmpty.NoThreads, content().empty)
    }

    @Test
    fun `courses that keep their forum on the web are counted, and all of them say so`() {
        given("a", ForumSyncResult.Synced, thread("d1"))
        given("b", ForumSyncResult.Denied)
        given("group", ForumSyncResult.Missing)
        viewModel.load()
        assertEquals(2, content().webOnlyCourses)

        given("a", ForumSyncResult.Denied)
        viewModel.load()
        assertEquals(ForumOverviewContent.WebOnly, viewModel.state.value.content)
    }

    @Test
    fun `without an answer the stored threads stay and say so`() {
        given("a", ForumSyncResult.Failed, thread("d1"))
        viewModel.load()
        assertTrue(content().isStale)

        given("a", ForumSyncResult.Failed)
        viewModel.load()
        assertEquals(ForumOverviewContent.Error, viewModel.state.value.content)
    }

    @Test
    fun `people who are hidden stay out, and their postings do not count`() {
        coEvery { hiddenAuthors.all(ORG) } returns listOf(HiddenAuthor(ORG, "u2", "Alex", 1))
        coEvery { postings.countsBy(setOf("u2"), ORG) } returns mapOf("kept" to 1)
        given(
            "a",
            ForumSyncResult.Synced,
            thread("theirs").copy(authorId = "u2"),
            thread("kept").copy(postingsCount = 2, unreadCount = 2),
        )
        viewModel.load()
        assertEquals(listOf("kept"), shown())
        assertEquals(1, content().threads.single().unreadCount)

        given("a", ForumSyncResult.Synced, thread("theirs").copy(authorId = "u2"))
        viewModel.load()
        assertEquals(ForumOverviewEmpty.OnlyHidden, content().empty)
    }

    @Test
    fun `coming back from a thread asks its course only, and everything before the first answer`() {
        viewModel.reload("a")
        coVerify(exactly = 1) { syncService.syncMarkedDiscussions("b", ORG) }

        viewModel.reload("a")
        coVerify(exactly = 2) { syncService.syncMarkedDiscussions("a", ORG) }
        coVerify(exactly = 1) { syncService.syncMarkedDiscussions("b", ORG) }
    }

    @Test
    fun `a thread read while the overview loads has its course asked once more`() {
        val answer = CompletableDeferred<ForumSyncResult>()
        coEvery { syncService.syncMarkedDiscussions("b", ORG) } coAnswers { answer.await() }

        viewModel.load()
        viewModel.reload("a")
        viewModel.reload("a")
        answer.complete(ForumSyncResult.Synced)

        coVerify(exactly = 2) { syncService.syncMarkedDiscussions("a", ORG) }
        coVerify(exactly = 1) { syncService.syncMarkedDiscussions("b", ORG) }
        assertEquals(false, viewModel.state.value.isRefreshing)
    }

    private fun given(courseId: String, result: ForumSyncResult, vararg stored: ForumDiscussion) {
        coEvery { syncService.syncMarkedDiscussions(courseId, ORG) } returns result
        coEvery { discussions.ofCourse(courseId, ORG) } returns stored.map { it.copy(courseId = courseId) }
    }

    private fun thread(id: String) = discussion(id)

    private fun content() = viewModel.state.value.content as ForumOverviewContent.Threads

    private fun shown() = content().threads.map { it.thread.id }

    private fun course(id: String) = Course(
        id = id,
        number = null,
        title = "Kurs $id",
        subtitle = null,
        description = null,
        courseType = null,
        location = null,
        semesterId = "now",
        orgId = ORG,
        colorGroup = null,
    )

    private fun semester(id: String, isCurrent: Boolean) = Semester(
        id = id,
        title = id,
        token = id,
        begin = 0,
        end = 1,
        isCurrent = isCurrent,
        visible = true,
        orgId = ORG,
    )
}
