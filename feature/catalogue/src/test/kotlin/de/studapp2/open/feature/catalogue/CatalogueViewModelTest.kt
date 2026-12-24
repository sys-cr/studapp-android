// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.catalogue

import de.studapp2.open.core.domain.CatalogueNode
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.PendingEnrolment
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.CatalogueRepository
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.feature.catalogue.CatalogueViewModel.SearchUiState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogueViewModelTest {

    private val repository = mockk<CatalogueRepository>(relaxed = true)
    private val courses = mockk<CourseRepository>(relaxed = true)
    private val followed = MutableStateFlow<List<PendingEnrolment>>(emptyList())
    private val prefs = mockk<AppPreferences>(relaxed = true) {
        every { pendingEnrolments(ORG) } returns followed
        coEvery { setPendingEnrolments(ORG, any()) } answers { followed.value = secondArg() }
    }
    private val now = System.currentTimeMillis() / 1000
    private val current = semester("s-now", begin = now - 1_000, end = now + 1_000)
    private val next = semester("s-next", begin = now + 2_000, end = now + 9_000)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        coEvery { repository.semesters(ORG) } returns listOf(current, next)
    }

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): CatalogueViewModel {
        val vm = CatalogueViewModel(ORG, repository, prefs, courses, now = { CLOCK })
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.searchState.collect {} }
        return vm
    }

    // ── Search ───────────────────────────────────────────────────────────────

    @Test
    fun `a course repeated across result pages is listed once`() = runTest {
        // Duplicate ids are duplicate LazyColumn keys – the list would crash.
        coEvery { repository.searchCourses("Logik", ORG, any()) } returns
            listOf(course("c1"), course("c2"), course("c1"))
        val vm = viewModel()

        vm.setQuery("Logik")
        advanceUntilIdle()

        assertEquals(SearchUiState.Results(listOf(course("c1"), course("c2"))), vm.searchState.value)
    }

    @Test
    fun `short queries do not search`() = runTest {
        val vm = viewModel()

        vm.setQuery(" Lo ")
        advanceUntilIdle()

        assertEquals(SearchUiState.Idle, vm.searchState.value)
        coVerify(exactly = 0) { repository.searchCourses(any(), any(), any()) }
    }

    @Test
    fun `typing is debounced into one search`() = runTest {
        coEvery { repository.searchCourses(any(), ORG, any()) } returns listOf(course("c1"))
        val vm = viewModel()
        advanceUntilIdle()

        vm.setQuery("Log")
        advanceTimeBy(100)
        vm.setQuery("Logi")
        advanceTimeBy(100)
        vm.setQuery("Logik")
        advanceUntilIdle()

        coVerify(exactly = 1) { repository.searchCourses(any(), ORG, any()) }
        coVerify { repository.searchCourses("Logik", ORG, "s-next") }
    }

    @Test
    fun `a failed search is an error with retry, not an empty result`() = runTest {
        coEvery { repository.searchCourses("Logik", ORG, any()) } throws IOException("offline")
        val vm = viewModel()
        vm.setQuery("Logik")
        advanceUntilIdle()
        assertEquals(SearchUiState.Error, vm.searchState.value)
        assertFalse(vm.searching.value)

        coEvery { repository.searchCourses("Logik", ORG, any()) } returns emptyList()
        vm.retrySearch()
        advanceUntilIdle()

        assertEquals(SearchUiState.Empty, vm.searchState.value)
    }

    @Test
    fun `the catalogue opens on the upcoming semester`() = runTest {
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.selectedSemesterTitle.collect {} }
        advanceUntilIdle()

        assertEquals("s-next", vm.selectedSemesterId.value)
        assertEquals("Semester s-next", vm.selectedSemesterTitle.value)
    }

    @Test
    fun `a failed semester lookup leaves the picker empty instead of crashing`() = runTest {
        coEvery { repository.semesters(ORG) } throws IOException("offline")
        val vm = viewModel()
        advanceUntilIdle()

        assertEquals(emptyList<Semester>(), vm.semesters.value)
        assertEquals(null, vm.selectedSemesterId.value)
    }

    // ── Tree browse ──────────────────────────────────────────────────────────

    @Test
    fun `a slow answer for the level just left does not replace the level shown`() = runTest {
        // Enter A, go back before A answers: A's late answer must not land on the
        // root.
        val nodeA = node("A")
        val slowA = CompletableDeferred<List<CatalogueNode>>()
        coEvery { repository.childNodes(null, any()) } returns listOf(nodeA, node("B"))
        coEvery { repository.childNodes("A", any()) } coAnswers { slowA.await() }
        val vm = viewModel()
        advanceUntilIdle()
        vm.ensureTreeLoaded()
        advanceUntilIdle()

        vm.enterNode(nodeA)
        advanceUntilIdle()
        assertTrue(vm.treeLoading.value)
        vm.treeBack()
        advanceUntilIdle()
        slowA.complete(listOf(node("A-child")))
        advanceUntilIdle()

        assertEquals(listOf(nodeA, node("B")), vm.nodes.value)
        assertEquals(emptyList<CatalogueNode>(), vm.path.value)
        assertFalse(vm.treeLoading.value)
    }

    @Test
    fun `a level lists its courses once each`() = runTest {
        val nodeA = node("A")
        coEvery { repository.childNodes("A", any()) } returns listOf(node("A1"), node("A1"))
        coEvery { repository.coursesAtNode("A", ORG, any()) } returns listOf(course("c1"), course("c1"))
        val vm = viewModel()
        advanceUntilIdle()

        vm.enterNode(nodeA)
        advanceUntilIdle()

        assertEquals(listOf(node("A1")), vm.nodes.value)
        assertEquals(listOf(course("c1")), vm.nodeCourses.value)
    }

    @Test
    fun `a failed level shows an error and retry loads it again`() = runTest {
        coEvery { repository.childNodes(null, any()) } throws IOException("offline")
        val vm = viewModel()
        advanceUntilIdle()
        vm.ensureTreeLoaded()
        advanceUntilIdle()
        assertTrue(vm.treeError.value)

        // Already failed: opening the browser again does not hammer the server.
        vm.ensureTreeLoaded()
        advanceUntilIdle()
        coVerify(exactly = 1) { repository.childNodes(null, any()) }

        coEvery { repository.childNodes(null, any()) } returns listOf(node("A"))
        vm.retryTree()
        advanceUntilIdle()
        assertFalse(vm.treeError.value)
        assertEquals(listOf(node("A")), vm.nodes.value)
    }

    @Test
    fun `back at the root hands control to the caller`() = runTest {
        val vm = viewModel()
        advanceUntilIdle()

        assertFalse(vm.treeBack())
        vm.enterNode(node("A"))
        assertTrue(vm.treeBack())
    }

    @Test
    fun `changing the semester pops the tree to the root of that semester`() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.enterNode(node("A"))
        advanceUntilIdle()

        vm.selectSemester("s-now")
        advanceUntilIdle()

        assertEquals(emptyList<CatalogueNode>(), vm.path.value)
        coVerify { repository.childNodes(null, "s-now") }
        // An unknown semester is ignored.
        vm.selectSemester("s-unknown")
        assertEquals("s-now", vm.selectedSemesterId.value)
    }

    // ── Open enrolments ──────────────────────────────────────────────────────

    @Test
    fun `leaving for Stud_IP follows the enrolment`() = runTest {
        val vm = viewModel()

        vm.follow(course("c1"))
        advanceUntilIdle()

        val row = followed.value.single()
        assertEquals("c1", row.courseId)
        assertEquals("Kurs c1", row.courseTitle)
        assertEquals(CLOCK, row.startedAt)
    }

    @Test
    fun `a membership ends the following and shows on the page`() = runTest {
        followed.value = listOf(PendingEnrolment("c1", "Kurs c1", CLOCK))
        coEvery { courses.enrolledCourseIds(ORG) } returns setOf("c1")
        val vm = viewModel()

        vm.refreshMembership("c1")
        advanceUntilIdle()

        assertTrue(vm.isMember.value)
        assertTrue(followed.value.isEmpty())
    }

    @Test
    fun `a failed membership read claims nothing and keeps the following`() = runTest {
        followed.value = listOf(PendingEnrolment("c1", "Kurs c1", CLOCK))
        coEvery { courses.enrolledCourseIds(ORG) } returns null
        val vm = viewModel()

        vm.refreshMembership("c1")
        advanceUntilIdle()

        assertFalse(vm.isMember.value)
        assertEquals(listOf("c1"), followed.value.map { it.courseId })
    }

    @Test
    fun `a read without the course keeps the following until the enrolment comes through`() = runTest {
        followed.value = listOf(PendingEnrolment("c1", "Kurs c1", CLOCK))
        coEvery { courses.enrolledCourseIds(ORG) } returns setOf("c2")
        val vm = viewModel()

        vm.refreshMembership("c1")
        advanceUntilIdle()

        assertFalse(vm.isMember.value)
        assertEquals(listOf("c1"), followed.value.map { it.courseId })
    }

    @Test
    fun `closing the page forgets the membership of the course it showed`() = runTest {
        coEvery { courses.enrolledCourseIds(ORG) } returns setOf("c1")
        val vm = viewModel()
        vm.refreshMembership("c1")
        advanceUntilIdle()

        vm.clearMembership()

        assertFalse(vm.isMember.value)
    }

    @Test
    fun `a late membership answer does not land on the course opened next`() = runTest {
        val answers = ArrayDeque(listOf(CompletableDeferred<Set<String>?>(), CompletableDeferred()))
        val (first, second) = answers.toList()
        coEvery { courses.enrolledCourseIds(ORG) } coAnswers { answers.removeFirst().await() }
        val vm = viewModel()
        vm.refreshMembership("c1")
        advanceUntilIdle()
        vm.clearMembership()
        vm.refreshMembership("c2")
        advanceUntilIdle()

        first.complete(setOf("c1"))
        advanceUntilIdle()
        assertFalse(vm.isMember.value)

        second.complete(setOf("c2"))
        advanceUntilIdle()
        assertTrue(vm.isMember.value)
    }

    @Test
    fun `a retry after an offline start loads the semesters too and scopes the tree`() = runTest {
        coEvery { repository.semesters(ORG) } returns emptyList()
        val vm = viewModel()
        vm.ensureTreeLoaded()
        advanceUntilIdle()
        assertTrue(vm.semesters.value.isEmpty())

        coEvery { repository.semesters(ORG) } returns listOf(current, next)
        vm.retryTree()
        advanceUntilIdle()

        assertEquals(listOf(current, next), vm.semesters.value)
        assertEquals("s-next", vm.selectedSemesterId.value)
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

    private fun node(id: String) = CatalogueNode(id = id, name = "Bereich $id", hasChildren = true)

    private fun semester(id: String, begin: Long, end: Long) = Semester(
        id = id,
        title = "Semester $id",
        token = id,
        begin = begin,
        end = end,
        isCurrent = false,
        visible = true,
        orgId = ORG,
    )

    private companion object {
        const val ORG = "org"

        /** A fixed moment, so a followed row carries a value the test can name. */
        const val CLOCK = 1_800_000_000L
    }
}
