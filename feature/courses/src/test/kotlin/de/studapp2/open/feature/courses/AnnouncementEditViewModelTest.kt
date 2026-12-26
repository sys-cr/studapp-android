// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.core.domain.AnnouncementEditError
import de.studapp2.open.core.domain.AnnouncementEditResult
import de.studapp2.open.core.repository.AnnouncementRepository
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.repository.SemesterRepository
import de.studapp2.open.feature.courses.CoursesViewModel.AnnouncementEditDone
import de.studapp2.open.feature.courses.CoursesViewModel.AnnouncementEditOutcome
import de.studapp2.open.feature.courses.CoursesViewModel.AnnouncementEditState
import de.studapp2.open.feature.courses.CoursesViewModel.ComposerDone
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/** Editing and deleting an announcement through the courses view model. */
@OptIn(ExperimentalCoroutinesApi::class)
class AnnouncementEditViewModelTest {

    private val courses = mockk<CourseRepository>(relaxed = true)
    private val semesters = mockk<SemesterRepository>(relaxed = true)
    private val announcements = mockk<AnnouncementRepository>(relaxed = true)
    private val preferences = mockk<AppPreferences>(relaxed = true) {
        every { pinnedCourseIds } returns MutableStateFlow(emptyList())
    }

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        every { semesters.getVisibleSemesters(ORG) } returns flowOf(emptyList())
        every { courses.getCoursesForSemester(any(), ORG) } returns flowOf(emptyList())
        coEvery { courses.teachingCourseIds(ORG) } returns setOf("c-taught")
    }

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = CoursesViewModel(
        courseRepository = courses,
        semesterRepository = semesters,
        announcementRepository = announcements,
        eventRepository = mockk(relaxed = true),
        messageRepository = mockk(relaxed = true),
        appPreferences = preferences,
        orgId = ORG,
    )

    private fun TestScope.listen(vm: CoursesViewModel): MutableList<AnnouncementEditDone> {
        val heard = mutableListOf<AnnouncementEditDone>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.announcementEditDone.collect { heard += it }
        }
        return heard
    }

    @Test
    fun `editing is offered for announcements of taught courses only`() = runTest {
        val vm = viewModel()
        advanceUntilIdle()

        assertTrue(vm.canEditAnnouncement(announcement(courseId = "c-taught")))
        assertFalse(vm.canEditAnnouncement(announcement(courseId = "c-attended")))
        assertFalse(vm.canEditAnnouncement(announcement(courseId = null)))
    }

    @Test
    fun `a saved edit confirms once and leaves the editor idle`() = runTest {
        coEvery { announcements.updateAnnouncement("n1", ORG, "Titel", "Text", 99L) } returns
            AnnouncementEditResult.Done
        val vm = viewModel()
        vm.openComposer("editor")

        vm.saveAnnouncement("n1", "Titel", "Text", 99L)
        advanceUntilIdle()

        assertEquals(ComposerDone("editor"), vm.composerDone.value)
        assertEquals(AnnouncementEditState.Idle, vm.announcementEditState.value)
    }

    @Test
    fun `a failed save keeps the reason for that announcement and confirms nothing`() = runTest {
        coEvery { announcements.updateAnnouncement(any(), any(), any(), any(), any()) } returns
            AnnouncementEditResult.Failed(AnnouncementEditError.Forbidden)
        val vm = viewModel()
        vm.openComposer("editor")

        vm.saveAnnouncement("n1", "Titel", "Text", null)
        advanceUntilIdle()

        assertEquals(
            AnnouncementEditState.SaveFailed("n1", AnnouncementEditError.Forbidden),
            vm.announcementEditState.value,
        )
        assertNull(vm.composerDone.value)
    }

    @Test
    fun `a save shows progress while in flight and ignores a second tap`() = runTest {
        val gate = CompletableDeferred<AnnouncementEditResult>()
        coEvery { announcements.updateAnnouncement(any(), any(), any(), any(), any()) } coAnswers { gate.await() }
        val vm = viewModel()

        vm.saveAnnouncement("n1", "Titel", "Text", null)
        vm.saveAnnouncement("n1", "Titel", "Text", null)
        vm.deleteAnnouncement("n1")
        advanceUntilIdle()
        assertEquals(AnnouncementEditState.Saving("n1"), vm.announcementEditState.value)
        // Reopening another editor must not wipe a request that is still running.
        vm.resetAnnouncementEdit()
        assertEquals(AnnouncementEditState.Saving("n1"), vm.announcementEditState.value)

        gate.complete(AnnouncementEditResult.Done)
        advanceUntilIdle()
        assertEquals(AnnouncementEditState.Idle, vm.announcementEditState.value)
        coVerify(exactly = 1) { announcements.updateAnnouncement(any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { announcements.deleteAnnouncement(any(), any()) }
    }

    @Test
    fun `deleting a second announcement waits for the first`() = runTest {
        val gate = CompletableDeferred<AnnouncementEditResult>()
        coEvery { announcements.deleteAnnouncement("n1", ORG) } coAnswers { gate.await() }
        coEvery { announcements.deleteAnnouncement("n2", ORG) } returns AnnouncementEditResult.Done
        val vm = viewModel()
        val heard = listen(vm)

        vm.deleteAnnouncement("n1")
        vm.deleteAnnouncement("n2")
        advanceUntilIdle()
        assertEquals(AnnouncementEditState.Deleting("n1"), vm.announcementEditState.value)

        gate.complete(AnnouncementEditResult.Done)
        advanceUntilIdle()
        assertEquals(listOf("n1", "n2"), heard.map { it.id })
    }

    @Test
    fun `blank input saves nothing`() = runTest {
        val vm = viewModel()

        vm.saveAnnouncement("n1", " ", "Text", null)
        vm.saveAnnouncement("n1", "Titel", "", null)
        advanceUntilIdle()

        coVerify(exactly = 0) { announcements.updateAnnouncement(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a deleted announcement is confirmed`() = runTest {
        coEvery { announcements.deleteAnnouncement("n1", ORG) } returns AnnouncementEditResult.Done
        val vm = viewModel()
        val heard = listen(vm)

        vm.deleteAnnouncement("n1")
        advanceUntilIdle()

        assertEquals(listOf(AnnouncementEditDone("n1", AnnouncementEditOutcome.Deleted)), heard)
        assertEquals(AnnouncementEditState.Idle, vm.announcementEditState.value)
    }

    @Test
    fun `deleting an announcement removed in the meantime counts as gone`() = runTest {
        coEvery { announcements.deleteAnnouncement("n1", ORG) } returns
            AnnouncementEditResult.Failed(AnnouncementEditError.NotFound)
        val vm = viewModel()
        val heard = listen(vm)

        vm.deleteAnnouncement("n1")
        advanceUntilIdle()

        assertEquals(listOf(AnnouncementEditDone("n1", AnnouncementEditOutcome.AlreadyRemoved)), heard)
        assertEquals(AnnouncementEditState.Idle, vm.announcementEditState.value)
    }

    @Test
    fun `a failed delete keeps its reason until dismissed`() = runTest {
        coEvery { announcements.deleteAnnouncement("n1", ORG) } returns
            AnnouncementEditResult.Failed(AnnouncementEditError.Network)
        val vm = viewModel()
        val heard = listen(vm)

        vm.deleteAnnouncement("n1")
        advanceUntilIdle()
        assertEquals(
            AnnouncementEditState.DeleteFailed("n1", AnnouncementEditError.Network),
            vm.announcementEditState.value,
        )
        assertTrue(heard.isEmpty())

        vm.resetAnnouncementEdit()
        assertEquals(AnnouncementEditState.Idle, vm.announcementEditState.value)
    }

    @Test
    fun `a retried delete after a network failure goes through`() = runTest {
        coEvery { announcements.deleteAnnouncement("n1", ORG) } returnsMany listOf(
            AnnouncementEditResult.Failed(AnnouncementEditError.Network),
            AnnouncementEditResult.Done,
        )
        val vm = viewModel()
        val heard = listen(vm)

        vm.deleteAnnouncement("n1")
        advanceUntilIdle()
        vm.deleteAnnouncement("n1")
        advanceUntilIdle()

        assertEquals(listOf(AnnouncementEditDone("n1", AnnouncementEditOutcome.Deleted)), heard)
    }

    private fun announcement(courseId: String?) = Announcement(
        id = "n1",
        title = "Titel",
        content = "Text",
        mkdate = 0,
        expire = null,
        authorId = null,
        courseId = courseId,
        orgId = ORG,
    )

    private companion object {
        const val ORG = "org"
    }
}
