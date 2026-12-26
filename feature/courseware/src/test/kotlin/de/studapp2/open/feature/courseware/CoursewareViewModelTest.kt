// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import de.studapp2.open.core.domain.courseware.CoursewareCapability
import de.studapp2.open.core.domain.courseware.CoursewareDecoder
import de.studapp2.open.core.domain.courseware.CoursewareElement
import de.studapp2.open.core.domain.courseware.CoursewareException
import de.studapp2.open.core.domain.courseware.CoursewareFailure
import de.studapp2.open.core.domain.courseware.CoursewareFileInfo
import de.studapp2.open.core.domain.courseware.CoursewareFileKind
import de.studapp2.open.core.domain.courseware.CoursewarePage
import de.studapp2.open.core.domain.courseware.CoursewarePurpose
import de.studapp2.open.core.domain.courseware.CoursewareRepository
import de.studapp2.open.core.domain.courseware.CoursewareSessionCache
import de.studapp2.open.core.domain.courseware.CoursewareSource
import de.studapp2.open.core.domain.courseware.CoursewareTreeAnswer
import de.studapp2.open.core.domain.courseware.CoursewareUnit
import de.studapp2.open.core.repository.FileRepository
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class CoursewareViewModelTest {

    /** Answers from the recorded fixtures; [failure] makes every call fail. */
    private class FixtureSource : CoursewareSource {
        var failure: CoursewareFailure? = null
        var pageFailure: CoursewareFailure? = null
        var treeFailure: CoursewareFailure? = null
        var fileInfo = CoursewareFileInfo(PDF, "skript.pdf", "application/pdf", 632, 0, true)
        val requests = mutableListOf<String>()

        private fun check() = failure?.let { throw CoursewareException(it) }

        override suspend fun routes(): Set<String> = CoursewareCapability.REQUIRED_ROUTES

        override suspend fun units(courseId: String): List<CoursewareUnit> {
            requests += "units"
            check()
            return CoursewareDecoder.units(data("units.json"), included("units.json"))
        }

        override suspend fun tree(unit: CoursewareUnit, etag: String?): CoursewareTreeAnswer {
            requests += "tree:${unit.id}"
            check()
            treeFailure?.let { throw CoursewareException(it) }
            val root = CoursewareElement(
                unit.rootId,
                unit.title,
                0,
                null,
                unit.rootCanVisit,
                CoursewarePurpose.Content,
            )
            return CoursewareTreeAnswer.Changed(
                CoursewareDecoder.tree(unit.id, root, data("descendants-unit${unit.id}.json"), more = false),
                null,
            )
        }

        override suspend fun page(elementId: String): CoursewarePage {
            requests += "page:$elementId"
            check()
            pageFailure?.let { throw CoursewareException(it) }
            val name = if (elementId == "14") "element-14-locked.json" else "element-$elementId.json"
            val doc = document(name)
            return CoursewareDecoder.page(doc["data"]!!.jsonObject, included(name))!!
        }

        override suspend fun file(fileId: String): CoursewareFileInfo {
            check()
            return fileInfo
        }
    }

    private val source = FixtureSource()
    private val repository = CoursewareRepository(source, CoursewareSessionCache(), "org")
    private var metered = false

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(start: String? = null, lastPage: CoursewareDestination.Page? = null) = CoursewareViewModel(
        repository = repository,
        files = mockk<FileRepository>(relaxed = true),
        courseId = COURSE,
        orgId = "org",
        images = mockk(relaxed = true),
        isMetered = { metered },
        startUnitId = start,
        lastPage = lastPage,
    )

    @Test
    fun `units load and a unit opens at its root page`() = runTest {
        val vm = viewModel()
        val units = (vm.state.value.units as CoursewareUnitsState.Loaded).units
        vm.openUnit(units[0])

        val page = vm.state.value.page as CoursewarePageState.Loaded
        assertEquals("1", page.page.element.id)
        assertEquals(listOf("units", "tree:1", "page:1"), source.requests)
    }

    @Test
    fun `on the unit list page moves and back do nothing`() = runTest {
        val vm = viewModel()

        vm.goTo("2")

        assertEquals(listOf(CoursewareDestination.Units), vm.state.value.stack)
        assertFalse(vm.back())
        assertEquals(listOf("units"), source.requests)
    }

    @Test
    fun `a single unit opens directly and back leaves Courseware`() = runTest {
        val vm = viewModel(start = "1")

        assertEquals(listOf(CoursewareDestination.Page("1", "1")), vm.state.value.stack)
        assertFalse(vm.back())
    }

    @Test
    fun `every opening asks for the page again, the tree once per unit entry`() = runTest {
        val vm = viewModel(start = "1")
        vm.goTo("2")
        vm.goTo("1")
        vm.goTo("2")

        assertEquals(2, source.requests.count { it == "page:2" })
        assertEquals(2, source.requests.count { it == "page:1" })
        assertEquals(1, source.requests.count { it.startsWith("tree") })
    }

    @Test
    fun `a sub-page replaces the page in place, so back leads to the unit list`() = runTest {
        val vm = viewModel()
        vm.openUnit((vm.state.value.units as CoursewareUnitsState.Loaded).units[0])
        vm.goTo("2")

        assertEquals(listOf(CoursewareDestination.Units, CoursewareDestination.Page("1", "2")), vm.state.value.stack)
        assertTrue(vm.back())
        assertEquals(listOf(CoursewareDestination.Units), vm.state.value.stack)
    }

    @Test
    fun `previous and next follow the tree`() = runTest {
        val vm = viewModel(start = "1")
        vm.goTo(vm.state.value.tree!!.next("1")!!.id)
        assertEquals(CoursewareDestination.Page("1", "2"), vm.state.value.destination)
    }

    @Test
    fun `a locked page is never requested`() = runTest {
        val vm = viewModel()
        vm.openUnit((vm.state.value.units as CoursewareUnitsState.Loaded).units[1])
        vm.goTo("14")

        assertTrue(vm.state.value.page is CoursewarePageState.Locked)
        assertFalse("page:14" in source.requests)
    }

    @Test
    fun `a locked task page stays locked and is not requested`() = runTest {
        val vm = viewModel(start = "1")
        vm.goTo("11")

        // The recorded homework page is a task and locked; the lock wins.
        assertTrue(vm.state.value.page is CoursewarePageState.Locked)
        assertFalse("page:11" in source.requests)
    }

    @Test
    fun `offline after a load shows the stale page, 404 shows gone and reloads the tree`() = runTest {
        val vm = viewModel(start = "1")
        source.pageFailure = CoursewareFailure.Offline
        vm.retry()
        assertTrue((vm.state.value.page as CoursewarePageState.Loaded).stale)

        source.pageFailure = CoursewareFailure.NotFound
        val trees = source.requests.count { it.startsWith("tree") }
        vm.retry()
        assertEquals(CoursewarePageState.Gone, vm.state.value.page)
        assertTrue(source.requests.count { it.startsWith("tree") } > trees + 1)
    }

    @Test
    fun `a page that is gone stays told as gone when the tree fails too`() = runTest {
        val vm = viewModel(start = "1")
        source.pageFailure = CoursewareFailure.NotFound
        source.treeFailure = CoursewareFailure.Unauthorized
        vm.goTo("2")
        assertEquals(CoursewarePageState.Gone, vm.state.value.page)
        assertEquals(null, vm.state.value.tree)
    }

    @Test
    fun `the page open when the system ended the app opens again`() = runTest {
        val page = CoursewareDestination.Page("1", "2")

        assertEquals(listOf(CoursewareDestination.Units, page), viewModel(lastPage = page).state.value.stack)
        assertEquals(listOf(page), viewModel(start = "1", lastPage = page).state.value.stack)
        val gone = CoursewareDestination.Page("no-longer-there", "2")
        assertEquals(listOf(CoursewareDestination.Units), viewModel(lastPage = gone).state.value.stack)
    }

    @Test
    fun `401 shows an error, never the old page`() = runTest {
        val vm = viewModel(start = "1")
        source.pageFailure = CoursewareFailure.Unauthorized
        vm.retry()
        assertEquals(CoursewarePageState.Failed(CoursewareFailure.Unauthorized), vm.state.value.page)
    }

    @Test
    fun `units fail without a session state`() = runTest {
        source.failure = CoursewareFailure.Server
        val vm = viewModel()
        assertEquals(CoursewareUnitsState.Failed(CoursewareFailure.Server), vm.state.value.units)
    }

    @Test
    fun `web path of the open page`() = runTest {
        val vm = viewModel(start = "1")
        assertEquals(
            "dispatch.php/course/courseware/courseware/1?cid=$COURSE#/structural_element/1",
            vm.webPath(),
        )
    }

    @Test
    fun `file checks`() = runTest {
        val vm = viewModel()
        assertTrue(vm.checkFile(PDF, CoursewareFileKind.Document) is CoursewareFileCheck.Ready)

        source.fileInfo = source.fileInfo.copy(size = 200_000_000)
        assertEquals(CoursewareFileCheck.TooLarge, vm.checkFile(PDF, CoursewareFileKind.Video))
        assertTrue(vm.checkFile(PDF, CoursewareFileKind.Document) is CoursewareFileCheck.Ready)
        metered = true
        assertTrue(vm.checkFile(PDF, CoursewareFileKind.Document) is CoursewareFileCheck.Confirm)

        source.fileInfo = source.fileInfo.copy(isDownloadable = false)
        assertEquals(CoursewareFileCheck.Unavailable, vm.checkFile(PDF, null))
        source.failure = CoursewareFailure.Offline
        assertEquals(CoursewareFileCheck.Failed, vm.checkFile(PDF, null))
        assertEquals(CoursewareFileCheck.Unavailable, vm.checkFile("../x", null))
    }

    @Test
    fun `the card shows only with a visitable unit`() = runTest {
        val card = CoursewareCardViewModel(repository, COURSE, enabled = true)
        card.refresh()
        assertEquals(CoursewareCardState.Visible(2, null), card.state.value)

        val off = CoursewareCardViewModel(repository, COURSE, enabled = false)
        assertEquals(CoursewareCardState.Hidden, off.state.value)
    }

    @Test
    fun `a failing check hides the card`() = runTest {
        source.failure = CoursewareFailure.Forbidden
        val card = CoursewareCardViewModel(
            CoursewareRepository(source, CoursewareSessionCache(), "org"),
            COURSE,
            enabled = true,
        )
        card.refresh()
        assertEquals(CoursewareCardState.Hidden, card.state.value)
    }

    @Test
    fun `without the registry flag no request is sent`() = runTest {
        CoursewareCardViewModel(repository, COURSE, enabled = false).refresh()
        assertTrue(source.requests.isEmpty())
    }

    private companion object {
        const val COURSE = "a07535cf2f8a72df33c12ddfa4b53dde"
        const val PDF = "99690e62ae1330ff96cf7b220b07939f"

        fun document(name: String): JsonObject {
            val root = generateSequence(File("").absoluteFile) { it.parentFile }
                .first { File(it, "settings.gradle.kts").isFile }
            val text = File(root, "core/src/test/resources/contract/courseware/$name").readText()
            return Json.parseToJsonElement(text).jsonObject
        }

        fun data(name: String) = (document(name)["data"] as JsonArray).map { it.jsonObject }

        fun included(name: String) = (document(name)["included"] as? JsonArray).orEmpty().map { it.jsonObject }
    }
}
