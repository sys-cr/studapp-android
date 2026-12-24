// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.HomeWidgetSetting
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.FileRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

/** The files tile of the home cover fills after a sign-in, and only then. */
@OptIn(ExperimentalCoroutinesApi::class)
class FirstFilesSyncTest {

    private val stored = MutableStateFlow(emptyList<FileRef>())
    private val courses = MutableStateFlow(emptyList<Course>())
    private val files = mockk<FileRepository> {
        every { getRecentFiles(ORG, any()) } returns stored
        coEvery { syncCourseFilesPreview(any(), ORG, any()) } coAnswers { delay(CRAWL_MS) }
    }

    private fun sync(widgets: List<HomeWidgetSetting> = emptyList()) = FirstFilesSync(
        orgId = ORG,
        files = files,
        preferences = mockk<AppPreferences> { every { homeWidgets } returns flowOf(widgets) },
        currentCourses = courses,
    )

    @Test
    fun `waits for the courses, then fetches the files of each`() = runTest {
        val sync = sync()
        launch { sync.run() }
        runCurrent()
        assertTrue(sync.running.value)
        coVerify(exactly = 0) { files.syncCourseFilesPreview(any(), any(), any()) }

        courses.value = listOf(course("a"), course("b"), course("c"))
        advanceUntilIdle()

        listOf("a", "b", "c").forEach { coVerify(exactly = 1) { files.syncCourseFilesPreview(it, ORG, any()) } }
        assertFalse(sync.running.value)
    }

    @Test
    fun `stored files or a hidden tile cause no requests`() = runTest {
        courses.value = listOf(course("a"))
        sync(listOf(HomeWidgetSetting(WIDGET_FILES, visible = false))).run()
        stored.value = listOf(mockk())
        sync().run()

        coVerify(exactly = 0) { files.syncCourseFilesPreview(any(), any(), any()) }
    }

    @Test
    fun `one failing course does not stop the others`() = runTest {
        coEvery { files.syncCourseFilesPreview("a", ORG, any()) } throws IOException("offline")
        courses.value = listOf(course("a"), course("b"))
        val sync = sync()

        sync.run()

        coVerify(exactly = 1) { files.syncCourseFilesPreview("b", ORG, any()) }
        assertFalse(sync.running.value)
    }

    @Test
    fun `without courses the wait ends`() = runTest {
        val sync = sync()
        sync.run()
        assertFalse(sync.running.value)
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
    )

    private companion object {
        const val ORG = "org"
        const val CRAWL_MS = 1_000L
    }
}
