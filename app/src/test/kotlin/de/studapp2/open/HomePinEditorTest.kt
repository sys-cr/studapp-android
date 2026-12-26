// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.repository.SemesterRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * The pin editor keeps offering a course pinned in an earlier semester until the
 * user unpins it, and nothing drops a pin on its own – not even one whose course
 * is no longer cached.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomePinEditorTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeEach
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun course(id: String, isStudyGroup: Boolean = false) = Course(
        id = id,
        number = null,
        title = id,
        subtitle = null,
        description = null,
        courseType = null,
        location = null,
        semesterId = null,
        orgId = ORG,
        isStudyGroup = isStudyGroup,
    )

    private val current = Semester(
        id = "ws25",
        title = "WS 25/26",
        token = "WS25",
        begin = 0,
        end = Long.MAX_VALUE,
        isCurrent = true,
        visible = true,
        orgId = ORG,
    )

    @Test
    fun `past-semester pin is listed until unpinned and no pin is dropped automatically`() = runTest(dispatcher) {
        val pins = MutableStateFlow(listOf("pastSeminar", "goneCourse"))
        val prefs = mockk<AppPreferences>(relaxed = true) {
            every { pinnedCourseIds } returns pins
            coEvery { setPinnedCourseIds(any()) } answers { pins.value = firstArg() }
        }
        val lecture = course("lecture")
        val group = course("group", isStudyGroup = true)
        val pastSeminar = course("pastSeminar")
        val courses = mockk<CourseRepository>(relaxed = true) {
            every { getCoursesForSemester("ws25", ORG) } returns flowOf(listOf(lecture, group))
            every { getStudyGroups(ORG) } returns flowOf(listOf(group))
            // "goneCourse" is pinned but no longer cached at all.
            every { getAllCourses(ORG) } returns flowOf(listOf(lecture, group, pastSeminar))
        }
        val semesters = mockk<SemesterRepository> {
            every { getVisibleSemesters(ORG) } returns flowOf(listOf(current))
        }
        val vm = HomeViewModel(
            orgId = ORG,
            eventRepository = mockk(relaxed = true),
            announcementRepository = mockk(relaxed = true),
            courseRepository = courses,
            semesterRepository = semesters,
            appPreferences = prefs,
            messageRepository = mockk(relaxed = true),
            fileRepository = mockk(relaxed = true),
            userRepository = mockk(relaxed = true),
            organizationRepository = mockk(relaxed = true),
        )
        val collector = launch { vm.pinCandidates.collect {} }
        advanceUntilIdle()

        assertEquals(listOf("lecture", "pastSeminar"), vm.pinCandidates.value.courses.map { it.id })
        assertEquals(listOf("group"), vm.pinCandidates.value.studyGroups.map { it.id })
        // Neither the past-semester pin nor the uncached one was cleaned up.
        assertEquals(listOf("pastSeminar", "goneCourse"), pins.value)

        vm.unpin("pastSeminar")
        advanceUntilIdle()

        assertEquals(listOf("lecture"), vm.pinCandidates.value.courses.map { it.id })
        assertEquals(listOf("goneCourse"), pins.value)
        collector.cancel()
    }

    @Test
    fun `two switches in quick succession both hold`() = runTest(dispatcher) {
        val pins = MutableStateFlow(emptyList<String>())
        val prefs = mockk<AppPreferences>(relaxed = true) {
            every { pinnedCourseIds } returns pins
            coEvery { setPinnedCourseIds(any()) } coAnswers {
                delay(10)
                pins.value = firstArg()
            }
        }
        val vm = HomeViewModel(
            orgId = ORG,
            eventRepository = mockk(relaxed = true),
            announcementRepository = mockk(relaxed = true),
            courseRepository = mockk(relaxed = true),
            semesterRepository = mockk(relaxed = true),
            appPreferences = prefs,
            messageRepository = mockk(relaxed = true),
            fileRepository = mockk(relaxed = true),
            userRepository = mockk(relaxed = true),
            organizationRepository = mockk(relaxed = true),
        )

        vm.pin("a")
        vm.pin("b")
        advanceUntilIdle()

        assertEquals(listOf("a", "b"), pins.value)
    }

    @Test
    fun `without a current semester from Stud_IP only study groups and pins are offered`() = runTest(dispatcher) {
        val prefs = mockk<AppPreferences>(relaxed = true) {
            every { pinnedCourseIds } returns MutableStateFlow(listOf("pastSeminar"))
        }
        val group = course("group", isStudyGroup = true)
        val pastSeminar = course("pastSeminar")
        val courses = mockk<CourseRepository>(relaxed = true) {
            every { getStudyGroups(ORG) } returns flowOf(listOf(group))
            every { getAllCourses(ORG) } returns flowOf(listOf(course("lecture"), group, pastSeminar))
        }
        // The instance flags no semester `is-current`; the app must not pick one by date.
        val semesters = mockk<SemesterRepository> {
            every { getVisibleSemesters(ORG) } returns flowOf(listOf(current.copy(isCurrent = false)))
        }
        val vm = HomeViewModel(
            orgId = ORG,
            eventRepository = mockk(relaxed = true),
            announcementRepository = mockk(relaxed = true),
            courseRepository = courses,
            semesterRepository = semesters,
            appPreferences = prefs,
            messageRepository = mockk(relaxed = true),
            fileRepository = mockk(relaxed = true),
            userRepository = mockk(relaxed = true),
            organizationRepository = mockk(relaxed = true),
        )
        val collector = launch { vm.pinCandidates.collect {} }
        advanceUntilIdle()

        assertEquals(listOf("pastSeminar"), vm.pinCandidates.value.courses.map { it.id })
        assertEquals(listOf("group"), vm.pinCandidates.value.studyGroups.map { it.id })
        collector.cancel()
    }

    private companion object {
        const val ORG = "org"
    }
}
