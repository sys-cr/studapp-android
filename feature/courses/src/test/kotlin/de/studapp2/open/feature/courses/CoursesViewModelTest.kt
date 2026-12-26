// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.CourseMember
import de.studapp2.open.core.domain.Lecturer
import de.studapp2.open.core.domain.LecturerSendError
import de.studapp2.open.core.domain.LecturerSendResult
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.core.repository.AnnouncementRepository
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.repository.MessageRepository
import de.studapp2.open.core.repository.SemesterRepository
import de.studapp2.open.feature.courses.CoursesViewModel.AnnounceState
import de.studapp2.open.feature.courses.CoursesViewModel.ComposerDone
import de.studapp2.open.feature.courses.CoursesViewModel.DetailCourse
import de.studapp2.open.feature.courses.CoursesViewModel.MembersState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class CoursesViewModelTest {

    private val courses = mockk<CourseRepository>(relaxed = true)
    private val semesters = mockk<SemesterRepository>(relaxed = true)
    private val announcements = mockk<AnnouncementRepository>(relaxed = true)
    private val messages = mockk<MessageRepository>(relaxed = true)
    private val pinned = MutableStateFlow(listOf("c-pinned"))
    private val preferences = mockk<AppPreferences>(relaxed = true) {
        every { pinnedCourseIds } returns pinned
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
        messageRepository = messages,
        appPreferences = preferences,
        orgId = ORG,
    )

    // ── Composer lifecycle ─────────────────────────────────────

    @Test
    fun `a delivered mass mail confirms once and leaves the composer idle`() = runTest {
        coEvery { messages.sendCourseMassMail("c1", "Betreff", "Text") } returns LecturerSendResult.Sent(12)
        val vm = viewModel()
        vm.openComposer("first")
        advanceUntilIdle()

        vm.submitComposer(isMassMail = true, courseId = "c1", title = "Betreff", body = "Text", expiresAt = null)
        advanceUntilIdle()

        assertEquals(ComposerDone("first", 12), vm.composerDone.value)
        assertEquals(AnnounceState.Idle, vm.announceState.value)
    }

    @Test
    fun `a composer opened again after a send stays open`() = runTest {
        coEvery { announcements.createCourseAnnouncement("c1", "Titel", "Text", null) } returns
            LecturerSendResult.Sent(null)
        val vm = viewModel()
        vm.openComposer("first")
        vm.submitComposer(isMassMail = false, courseId = "c1", title = "Titel", body = "Text", expiresAt = null)
        advanceUntilIdle()

        vm.openComposer("second")

        // The confirmation left behind names the first one.
        assertEquals(ComposerDone("first"), vm.composerDone.value)
        assertEquals(AnnounceState.Idle, vm.announceState.value)
    }

    @Test
    fun `a composer recreated after its send went out still learns of it`() = runTest {
        coEvery { messages.sendCourseMassMail(any(), any(), any()) } returns LecturerSendResult.Sent(12)
        val vm = viewModel()
        vm.openComposer("first")
        vm.sendMassMail("c1", "Betreff", "Text")
        // Nobody listens while the screen is rebuilt.
        advanceUntilIdle()

        vm.openComposer("first")

        assertEquals(ComposerDone("first", 12), vm.composerDone.first())
    }

    @Test
    fun `an announcement send refreshes the news after delivery`() = runTest {
        coEvery { announcements.createCourseAnnouncement("c1", "Titel", "Text", 99L) } returns
            LecturerSendResult.Sent(null)
        val vm = viewModel()
        vm.openComposer("first")

        vm.createAnnouncement("c1", "Titel", "Text", expiresAt = 99L)
        advanceUntilIdle()

        assertEquals(ComposerDone("first"), vm.composerDone.value)
        coVerify(exactly = 1) { announcements.syncAnnouncements(ORG) }
    }

    @Test
    fun `a rejected send keeps its reason and confirms nothing`() = runTest {
        coEvery { messages.sendCourseMassMail(any(), any(), any()) } returns
            LecturerSendResult.Failed(LecturerSendError.RateLimited)
        val vm = viewModel()
        vm.openComposer("first")

        vm.sendMassMail("c1", "Betreff", "Text")
        advanceUntilIdle()

        assertEquals(AnnounceState.Error(LecturerSendError.RateLimited), vm.announceState.value)
        assertNull(vm.composerDone.value)
    }

    @Test
    fun `a failed send is cleared when the composer reopens`() = runTest {
        coEvery { announcements.createCourseAnnouncement(any(), any(), any(), any()) } returns
            LecturerSendResult.Failed(LecturerSendError.Network)
        val vm = viewModel()
        vm.createAnnouncement("c1", "Titel", "Text", expiresAt = null)
        advanceUntilIdle()

        vm.openComposer("next")

        assertEquals(AnnounceState.Idle, vm.announceState.value)
    }

    @Test
    fun `a send in flight survives the composer being recreated`() = runTest {
        val gate = CompletableDeferred<LecturerSendResult>()
        coEvery { messages.sendCourseMassMail(any(), any(), any()) } coAnswers { gate.await() }
        val vm = viewModel()
        vm.sendMassMail("c1", "Betreff", "Text")
        advanceUntilIdle()

        vm.openComposer("next")

        assertEquals(AnnounceState.Sending, vm.announceState.value)
        gate.complete(LecturerSendResult.Sent(1))
        advanceUntilIdle()
    }

    @Test
    fun `taught courses missing after an offline start are read once the server answers`() = runTest {
        coEvery { courses.teachingCourseIds(ORG) } returns emptySet()
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(emptySet<String>(), vm.teachingCourseIds.value)

        coEvery { courses.teachingCourseIds(ORG) } returns setOf("c-taught")
        coEvery { courses.courseLecturers("c-taught") } returns listOf(mockk())
        vm.loadCourseExtras("c-taught")
        advanceUntilIdle()
        assertEquals(setOf("c-taught"), vm.teachingCourseIds.value)

        // A later failure reads as empty and takes nothing away.
        coEvery { courses.teachingCourseIds(ORG) } returns emptySet()
        vm.refresh()
        advanceUntilIdle()
        assertEquals(setOf("c-taught"), vm.teachingCourseIds.value)
    }

    @Test
    fun `a second tap while a text is on its way sends nothing`() = runTest {
        coEvery { messages.sendCourseMassMail(any(), any(), any()) } returns LecturerSendResult.Sent(12)
        coEvery { announcements.createCourseAnnouncement(any(), any(), any(), any()) } returns
            LecturerSendResult.Sent(null)
        val vm = viewModel()

        repeat(2) { vm.sendMassMail("c1", "Betreff", "Text") }
        advanceUntilIdle()
        repeat(2) { vm.createAnnouncement("c1", "Titel", "Text", expiresAt = null) }
        advanceUntilIdle()

        coVerify(exactly = 1) { messages.sendCourseMassMail(any(), any(), any()) }
        coVerify(exactly = 1) { announcements.createCourseAnnouncement(any(), any(), any(), any()) }
    }

    @Test
    fun `blank input sends nothing`() = runTest {
        val vm = viewModel()
        vm.submitComposer(isMassMail = true, courseId = "c1", title = " ", body = "Text", expiresAt = null)
        vm.submitComposer(isMassMail = false, courseId = "c1", title = "Titel", body = "", expiresAt = null)
        advanceUntilIdle()

        coVerify(exactly = 0) { messages.sendCourseMassMail(any(), any(), any()) }
        coVerify(exactly = 0) { announcements.createCourseAnnouncement(any(), any(), any(), any()) }
    }

    @Test
    fun `the composer shows sending while the request is in flight`() = runTest {
        val gate = CompletableDeferred<LecturerSendResult>()
        coEvery { messages.sendCourseMassMail(any(), any(), any()) } coAnswers { gate.await() }
        val vm = viewModel()

        vm.sendMassMail("c1", "Betreff", "Text")
        advanceUntilIdle()
        assertEquals(AnnounceState.Sending, vm.announceState.value)

        gate.complete(LecturerSendResult.Sent(null))
        advanceUntilIdle()
        assertEquals(AnnounceState.Idle, vm.announceState.value)
    }

    // ── Course detail switching ────────────────────────────────

    @Test
    fun `the previous course's lecturers never show on the next course`() = runTest {
        val slowA = CompletableDeferred<List<Lecturer>>()
        coEvery { courses.courseLecturers("A") } coAnswers { slowA.await() }
        coEvery { courses.courseLecturers("B") } returns listOf(Lecturer("u-b", "Prof. B"))
        val vm = viewModel()

        vm.loadCourseExtras("A")
        advanceUntilIdle()
        vm.loadCourseExtras("B")
        // Before B's answer the screen shows nobody – not A's lecturer.
        assertEquals(emptyList<Lecturer>(), vm.lecturers.value.forCourse("B"))

        advanceUntilIdle()
        slowA.complete(listOf(Lecturer("u-a", "Prof. A")))
        advanceUntilIdle()

        assertEquals(listOf(Lecturer("u-b", "Prof. B")), vm.lecturers.value.forCourse("B"))
    }

    @Test
    fun `a lecturer list of another course is never handed out`() {
        val forA = CoursesViewModel.CourseLecturers("A", listOf(Lecturer("u-a", "Prof. A")))

        assertEquals(emptyList<Lecturer>(), forA.forCourse("B"))
        assertEquals(forA.lecturers, forA.forCourse("A"))
        assertEquals(emptyList<Lecturer>(), null.forCourse("A"))
    }

    @Test
    fun `a late lookup of the previous course does not resolve the next one`() = runTest {
        val slowA = CompletableDeferred<Course?>()
        coEvery { courses.getCourseById("A", ORG) } coAnswers { slowA.await() }
        coEvery { courses.getCourseById("B", ORG) } returns course("B")
        val vm = viewModel()

        vm.loadCourseExtras("A")
        advanceUntilIdle()
        vm.loadCourseExtras("B")
        advanceUntilIdle()
        slowA.complete(null)
        advanceUntilIdle()

        assertEquals(DetailCourse.Resolved(course("B")), vm.detailCourse.value)
    }

    @Test
    fun `a failed course lookup resolves to not found instead of hanging`() = runTest {
        coEvery { courses.getCourseById("A", ORG) } throws IOException("offline")
        val vm = viewModel()

        vm.loadCourseExtras("A")
        advanceUntilIdle()

        assertEquals(DetailCourse.Resolved(null), vm.detailCourse.value)
    }

    @Test
    fun `a late roster of the previous course does not replace the next one`() = runTest {
        val slowA = CompletableDeferred<List<CourseMember>>()
        coEvery { courses.courseMembers("A") } coAnswers { slowA.await() }
        coEvery { courses.courseMembers("B") } returns listOf(CourseMember("m-b", "B", "autor"))
        val vm = viewModel()

        vm.loadMembers("A")
        advanceUntilIdle()
        vm.loadMembers("B")
        advanceUntilIdle()
        slowA.complete(listOf(CourseMember("m-a", "A", "autor")))
        advanceUntilIdle()

        assertEquals(MembersState.Loaded(listOf(CourseMember("m-b", "B", "autor"))), vm.members.value)
    }

    @Test
    fun `a roster that cannot be loaded is an error, not an empty course`() = runTest {
        coEvery { courses.courseMembers("A") } throws IOException("offline")
        val vm = viewModel()

        vm.loadMembers("A")
        advanceUntilIdle()

        assertEquals(MembersState.Error, vm.members.value)
    }

    // ── List, semesters, pins ────────────────────────────────────────────────

    @Test
    fun `the list follows the current semester until the user picks another`() = runTest {
        val now = System.currentTimeMillis() / 1000
        val current = semester("now", begin = now - 1_000, end = now + 1_000)
        val earlier = semester("before", begin = now - 10_000, end = now - 2_000)
        every { semesters.getVisibleSemesters(ORG) } returns flowOf(listOf(earlier, current))
        every { courses.getCoursesForSemester("now", ORG) } returns flowOf(listOf(course("c-now")))
        every { courses.getCoursesForSemester("before", ORG) } returns flowOf(listOf(course("c-before")))
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertEquals(CoursesUiState.Loaded(listOf(course("c-now"))), vm.uiState.value)

        vm.switchSemester("before")
        advanceUntilIdle()

        assertEquals(CoursesUiState.Loaded(listOf(course("c-before"))), vm.uiState.value)
        coVerify { courses.syncCoursesForSemester("before", ORG) }
    }

    @Test
    fun `a failing course store shows an error instead of an empty list`() = runTest {
        every { courses.getCoursesForSemester(any(), ORG) } returns flow { throw IOException("disk") }
        val vm = viewModel()
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(CoursesUiState.Error, vm.uiState.value)
    }

    @Test
    fun `pinning adds to the stored pins instead of the not yet loaded placeholder`() = runTest {
        val vm = viewModel()

        vm.togglePin("c-new")
        advanceUntilIdle()
        vm.togglePin("c-pinned")
        advanceUntilIdle()

        coVerify { preferences.setPinnedCourseIds(listOf("c-pinned", "c-new")) }
        coVerify { preferences.setPinnedCourseIds(emptyList()) }
    }

    @Test
    fun `teaching courses are known after start`() = runTest {
        val vm = viewModel()
        advanceUntilIdle()

        assertTrue(vm.isTeaching("c-taught"))
        assertEquals(false, vm.isTeaching("c-other"))
    }

    @Test
    fun `a failed refresh of the list is told`() = runTest {
        coEvery { courses.syncCoursesForSemester(any(), any()) } throws java.io.IOException("offline")
        val vm = viewModel()
        var told = 0
        backgroundScope.launch { vm.refreshFailed.collect { told++ } }

        vm.refresh()
        advanceUntilIdle()
        runCurrent()

        assertEquals(1, told)
        assertFalse(vm.refreshing.value)
    }

    @Test
    fun `the detail refresh reports progress and survives a failing sync`() = runTest {
        coEvery { courses.syncCoursesForSemester(any(), any()) } throws IOException("offline")
        val vm = viewModel()

        vm.refreshCourseDetail()
        advanceUntilIdle()

        assertEquals(false, vm.detailRefreshing.value)
        coVerify { announcements.syncAnnouncements(ORG) }
    }

    private fun course(id: String) = Course(
        id = id,
        number = null,
        title = "Kurs $id",
        subtitle = null,
        description = null,
        courseType = null,
        location = null,
        semesterId = null,
        orgId = ORG,
    )

    private fun semester(id: String, begin: Long, end: Long) = Semester(
        id = id,
        title = id,
        token = id,
        begin = begin,
        end = end,
        isCurrent = false,
        visible = true,
        orgId = ORG,
    )

    private companion object {
        const val ORG = "org"
    }
}
