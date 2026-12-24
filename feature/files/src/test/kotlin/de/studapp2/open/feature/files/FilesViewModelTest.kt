// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.repository.FileRepository
import de.studapp2.open.core.repository.SemesterRepository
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
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class FilesViewModelTest {
    private val storedCourses = MutableStateFlow<List<Course>>(emptyList())
    private val storedSemesters = MutableStateFlow<List<Semester>>(emptyList())
    private val courses = mockk<CourseRepository>(relaxed = true) {
        every { getAllCourses(ORG) } returns storedCourses
        every { getCoursesForSemester(any(), ORG) } returns storedCourses
    }
    private val files = mockk<FileRepository>(relaxed = true) {
        every { getCourseFiles(any(), ORG) } returns flowOf(emptyList())
    }
    private val semesters = mockk<SemesterRepository>(relaxed = true) {
        every { getVisibleSemesters(ORG) } returns storedSemesters
    }

    @BeforeEach
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): FilesViewModel {
        val vm = FilesViewModel(courses, files, semesters, mockk(relaxed = true), ORG)
        backgroundScope.launch { vm.loadError.collect {} }
        backgroundScope.launch { vm.loadingFiles.collect {} }
        backgroundScope.launch { vm.courses.collect {} }
        return vm
    }

    @Test
    fun `an empty store loads its courses, reports the failure and recovers on retry`() = runTest {
        val sync = CompletableDeferred<Unit>()
        coEvery { courses.syncCoursesForSemester("", ORG) } coAnswers { sync.await() }
        val vm = viewModel()
        advanceUntilIdle()
        assertTrue(vm.loadingFiles.value)

        sync.completeExceptionally(IOException("offline"))
        advanceUntilIdle()
        assertFalse(vm.loadingFiles.value)
        assertTrue(vm.loadError.value)

        // No semester is known; the retry works all the same.
        coEvery { courses.syncCoursesForSemester("", ORG) } returns Unit
        vm.retryLoad()
        advanceUntilIdle()
        assertFalse(vm.loadError.value)
        assertFalse(vm.refreshing.value)
        coVerify(exactly = 2) { courses.syncCoursesForSemester("", ORG) }
    }

    @Test
    fun `stored courses are not fetched again, a failed file sync is an error`() = runTest {
        storedCourses.value = listOf(course("c1"))
        coEvery { files.syncCourseFilesPreview("c1", ORG, any()) } throws IOException("offline")
        val vm = viewModel()
        vm.syncCoursePreviews(listOf("c1"))
        advanceUntilIdle()
        assertTrue(vm.loadError.value)
        coVerify(exactly = 0) { courses.syncCoursesForSemester(any(), any()) }

        coEvery { files.syncCourseFilesPreview("c1", ORG, any()) } returns Unit
        vm.refreshCourses()
        advanceUntilIdle()
        assertFalse(vm.loadError.value)
    }

    private fun course(id: String) = Course(
        id = id,
        number = null,
        title = id,
        subtitle = null,
        description = null,
        courseType = null,
        location = null,
        semesterId = null,
        orgId = ORG,
        colorGroup = null,
    )

    private companion object {
        const val ORG = "org"
    }
}
