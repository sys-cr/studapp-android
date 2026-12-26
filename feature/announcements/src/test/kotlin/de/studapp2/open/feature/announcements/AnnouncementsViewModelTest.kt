// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.announcements

import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.repository.AnnouncementRepository
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.repository.ListWindow
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class AnnouncementsViewModelTest {

    private val repository = mockk<AnnouncementRepository>(relaxed = true)
    private val courses = mockk<CourseRepository>(relaxed = true)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        every { courses.getAllCourses(ORG) } returns flowOf(emptyList())
    }

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private var synced = true

    private fun viewModel() = AnnouncementsViewModel(repository, courses, ORG, hasSynced = { synced })

    @Test
    fun `a refresh reads the store again after it failed`() = runTest {
        every { repository.getAnnouncements(ORG, any()) } returnsMany listOf(
            flow { throw java.io.IOException("store") },
            flowOf(emptyList()),
        )
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(AnnouncementsUiState.Error, vm.uiState.value)

        vm.refresh()
        advanceUntilIdle()
        assertEquals(AnnouncementsUiState.Loaded(emptyList()), vm.uiState.value)
    }

    @Test
    fun `an empty store is loading, then an error while the server was never reached`() = runTest {
        synced = false
        every { repository.getAnnouncements(ORG, any()) } returns flowOf(emptyList())
        val gate = CompletableDeferred<Unit>()
        coEvery { repository.syncAnnouncements(ORG) } coAnswers { gate.await() }
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(AnnouncementsUiState.Loading, vm.uiState.value)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(AnnouncementsUiState.Error, vm.uiState.value)

        coEvery { repository.syncAnnouncements(ORG) } answers { synced = true }
        vm.refresh()
        advanceUntilIdle()
        assertEquals(AnnouncementsUiState.Loaded(emptyList()), vm.uiState.value)
    }

    @Test
    fun `the cached page is shown`() = runTest {
        val item = news("a1")
        every { repository.getAnnouncements(ORG, ListWindow.PAGE) } returns flowOf(listOf(item))
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(AnnouncementsUiState.Loaded(listOf(item)), vm.uiState.value)
    }

    @Test
    fun `a failing store is an error, not an empty list`() = runTest {
        every { repository.getAnnouncements(ORG, any()) } returns flow { throw IOException("disk") }
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(AnnouncementsUiState.Error, vm.uiState.value)
    }

    @Test
    fun `course titles are resolved for the cluster headers`() = runTest {
        every { repository.getAnnouncements(ORG, any()) } returns flowOf(emptyList())
        every { courses.getAllCourses(ORG) } returns flowOf(listOf(course("c1", "12345 Logik")))
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.courseTitles.collect {} }
        advanceUntilIdle()

        assertEquals(mapOf("c1" to course("c1", "12345 Logik").displayTitle), vm.courseTitles.value)
    }

    @Test
    fun `a refresh that fails offline does not crash`() = runTest {
        every { repository.getAnnouncements(ORG, any()) } returns flowOf(emptyList())
        coEvery { repository.syncAnnouncements(ORG) } throws IOException("offline")
        val vm = viewModel()

        vm.refresh()
        advanceUntilIdle()

        coVerify(exactly = 1) { repository.syncAnnouncements(ORG) }
    }

    @Test
    fun `a refresh shows the indicator until the sync ends`() = runTest {
        every { repository.getAnnouncements(ORG, any()) } returns flowOf(emptyList())
        val gate = CompletableDeferred<Unit>()
        coEvery { repository.syncAnnouncements(ORG) } coAnswers { gate.await() }
        val vm = viewModel()

        vm.refresh()
        advanceUntilIdle()
        assertEquals(true, vm.refreshing.value)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(false, vm.refreshing.value)
    }

    @Test
    fun `the selection is marked read in one write`() = runTest {
        every { repository.getAnnouncements(ORG, any()) } returns flowOf(emptyList())
        val vm = viewModel()

        vm.markRead(listOf("a1", "a3"))
        vm.markRead(emptyList())
        advanceUntilIdle()

        coVerify(exactly = 1) { repository.markRead(listOf("a1", "a3"), ORG) }
        coVerify(exactly = 1) { repository.markRead(any<Collection<String>>(), ORG) }
    }

    @Test
    fun `marking read is handed to the store`() = runTest {
        every { repository.getAnnouncements(ORG, any()) } returns flowOf(emptyList())
        val vm = viewModel()

        vm.markRead("a1")
        advanceUntilIdle()

        coVerify { repository.markRead("a1") }
    }

    @Test
    fun `mark all read acts on the unread announcements the filter shows`() = runTest {
        val items = listOf(
            news("a1", title = "Klausur Logik"),
            news("a2", title = "Klausur Analysis", isRead = true),
            news("a3", title = "Mensa geschlossen"),
            news("a4", title = "Raumänderung", courseId = "c1"),
        )
        every { repository.getAnnouncements(ORG, any()) } returns flowOf(items)
        every { courses.getAllCourses(ORG) } returns flowOf(listOf(course("c1", "Klausurtraining")))
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.courseTitles.collect {} }
        advanceUntilIdle()

        vm.markAllReadInFilter("  klausur ")
        advanceUntilIdle()

        // a2 is already read, a3 does not match; a4 matches through its course title.
        coVerify(exactly = 1) { repository.markRead(listOf("a1", "a4"), ORG) }
        coVerify(exactly = 0) { repository.markRead(match<Collection<String>> { "a3" in it }, ORG) }
    }

    @Test
    fun `mark all read without a filter covers the whole loaded list`() = runTest {
        every { repository.getAnnouncements(ORG, any()) } returns flowOf(listOf(news("a1"), news("a2")))
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.markAllReadInFilter("")
        advanceUntilIdle()

        coVerify(exactly = 1) { repository.markRead(listOf("a1", "a2"), ORG) }
    }

    @Test
    fun `mark all read with nothing unread in the filter writes nothing`() = runTest {
        every { repository.getAnnouncements(ORG, any()) } returns flowOf(listOf(news("a1", isRead = true), news("a2")))
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.markAllReadInFilter("gibt es nicht")
        advanceUntilIdle()

        coVerify(exactly = 0) { repository.markRead(any<Collection<String>>(), any()) }
    }

    @Test
    fun `a failing bulk mark does not crash`() = runTest {
        every { repository.getAnnouncements(ORG, any()) } returns flowOf(listOf(news("a1")))
        coEvery { repository.markRead(any<Collection<String>>(), ORG) } throws IOException("disk")
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()

        vm.markAllReadInFilter("")
        advanceUntilIdle()

        coVerify(exactly = 1) { repository.markRead(listOf("a1"), ORG) }
    }

    private fun news(id: String, title: String = "Titel", isRead: Boolean = false, courseId: String? = null) =
        Announcement(
            id = id,
            title = title,
            content = "Text",
            mkdate = 1,
            expire = null,
            authorId = null,
            courseId = courseId,
            orgId = ORG,
            isRead = isRead,
        )

    private fun course(id: String, title: String) = Course(
        id = id,
        number = "12345",
        title = title,
        subtitle = null,
        description = null,
        courseType = null,
        location = null,
        semesterId = null,
        orgId = ORG,
    )

    private companion object {
        const val ORG = "org"
    }
}
