// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.repository.UserRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    private val courses = mockk<CourseRepository>(relaxed = true)
    private val users = mockk<UserRepository>(relaxed = true)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        every { courses.getAllCourses(ORG) } returns flowOf(emptyList())
        every { courses.getStudyGroups(ORG) } returns flowOf(emptyList())
    }

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = HomeViewModel(
        orgId = ORG,
        eventRepository = mockk(relaxed = true) {
            every { getEventsInRange(any(), any(), ORG) } returns flowOf(emptyList())
        },
        announcementRepository = mockk(relaxed = true) {
            every { getUnreadAnnouncements(ORG, any()) } returns flowOf(emptyList())
            every { getUnreadAnnouncementCount(ORG) } returns flowOf(0)
        },
        courseRepository = courses,
        semesterRepository = mockk(relaxed = true) {
            every { getVisibleSemesters(ORG) } returns flowOf(emptyList())
        },
        appPreferences = mockk(relaxed = true) { every { pinnedCourseIds } returns flowOf(emptyList()) },
        messageRepository = mockk(relaxed = true) {
            every { getUnread(ORG, any()) } returns flowOf(emptyList())
            every { getUnreadCount(ORG) } returns flowOf(0)
        },
        fileRepository = mockk(relaxed = true) {
            every { getRecentFiles(ORG, any()) } returns flowOf(emptyList())
        },
        userRepository = users,
        organizationRepository = mockk(relaxed = true),
    )

    @Test
    fun `every stored course is there to be looked up as the current one`() = runTest {
        val stored = (1..6).map { course("c$it") }
        every { courses.getAllCourses(ORG) } returns flowOf(stored)
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(stored.map { it.id }, vm.uiState.value.courses.map { it.id })
    }

    @Test
    fun `an identity missing after an offline start is read again, a known one is not`() = runTest {
        coEvery { users.fetchProfile(ORG) } returns null
        coEvery { courses.teachingCourseIds(ORG) } returns emptySet()
        val vm = viewModel()
        advanceUntilIdle()
        assertNull(vm.profile.value)

        coEvery { users.fetchProfile(ORG) } returns PROFILE
        coEvery { courses.teachingCourseIds(ORG) } returns setOf("c1")
        vm.loadIdentityIfMissing()
        advanceUntilIdle()
        assertEquals(PROFILE, vm.profile.value)
        assertEquals(setOf("c1"), vm.teachingCourseIds.value)

        vm.loadIdentityIfMissing()
        advanceUntilIdle()
        coVerify(exactly = 2) { users.fetchProfile(ORG) }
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

    private companion object {
        const val ORG = "org"
        val PROFILE = UserProfile("u1", "dev", "Dev Student", "Dev", "Student", null, null, setOf("autor"), ORG)
    }
}
