// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.snapshots

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import de.studapp2.open.core.domain.courseware.CoursewareDecoder
import de.studapp2.open.core.domain.courseware.CoursewareElement
import de.studapp2.open.core.domain.courseware.CoursewareFailure
import de.studapp2.open.core.domain.courseware.CoursewarePage
import de.studapp2.open.core.domain.courseware.CoursewarePurpose
import de.studapp2.open.core.domain.courseware.CoursewareTree
import de.studapp2.open.core.domain.courseware.CoursewareUnit
import de.studapp2.open.core.domain.courseware.CoursewareWidth
import de.studapp2.open.feature.courseware.BlockHandlers
import de.studapp2.open.feature.courseware.CoursewareContents
import de.studapp2.open.feature.courseware.CoursewareDestination
import de.studapp2.open.feature.courseware.CoursewarePageScreen
import de.studapp2.open.feature.courseware.CoursewarePageState
import de.studapp2.open.feature.courseware.CoursewareUiState
import de.studapp2.open.feature.courseware.CoursewareUnitsScreen
import de.studapp2.open.feature.courseware.CoursewareUnitsState
import de.studapp2.open.feature.courseware.PageHandlers
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Courseware screens from the answers recorded on Stud.IP 6.2: unit list,
 * table of contents (deep, with locked pages), pages with every natively
 * shown block type, fallback rows, empty, loading, error and "not up to date".
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = RobolectricDeviceQualifiers.Pixel5)
class CoursewareSnapshotTest {

    @Test
    fun units() = snapshotMatrix("courseware_units") {
        CoursewareUnitsScreen(CoursewareUnitsState.Loaded(units + lockedUnit, stale = false), {}, {}, {})
    }

    @Test
    fun unitsEmpty() = snapshotMatrix("courseware_units_empty") {
        CoursewareUnitsScreen(CoursewareUnitsState.Loaded(emptyList(), stale = false), {}, {}, {})
    }

    /** Content from the session memory with nothing in it: the note above the empty state. */
    @Test
    fun unitsStaleEmpty() = snapshotMatrix("courseware_units_stale_empty") {
        CoursewareUnitsScreen(CoursewareUnitsState.Loaded(emptyList(), stale = true), {}, {}, {})
    }

    @Test
    fun unitsLoading() = snapshotMatrix("courseware_units_loading") {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            CoursewareUnitsScreen(CoursewareUnitsState.Loading, {}, {}, {})
        }
    }

    @Test
    fun unitsError() = snapshotMatrix("courseware_units_error") {
        CoursewareUnitsScreen(CoursewareUnitsState.Failed(CoursewareFailure.Offline), {}, {}, {})
    }

    @Test
    fun contents() = snapshotMatrix("courseware_toc") {
        CoursewareContents(tree(0), currentId = "9", onSelect = {}, onOpenMoreInWeb = {})
    }

    @Test
    fun contentsLocked() = snapshotMatrix("courseware_toc_locked") {
        CoursewareContents(tree(1), currentId = "12", onSelect = {}, onOpenMoreInWeb = {})
    }

    /** Headline, text with table, key point, code, links (https and http), dates, typewriter. */
    @Test
    fun pageText() = snapshotMatrix("courseware_page_text") { Page(page("element-2.json"), "2") }

    /** Documents, download, audio and video (file and web), folder, gallery fallback, embed, iframes. */
    @Test
    fun pageFiles() = snapshotMatrix("courseware_page_files") { Page(page("element-3.json"), "3") }

    /** Accordion, tabs, timeline and the fallback rows. */
    @Test
    fun pageSections() = snapshotMatrix("courseware_page_sections") { Page(page("element-4.json"), "4") }

    @Test
    fun pageStale() = snapshotMatrix("courseware_page_stale") {
        Page(page("element-1.json"), "1", stale = true)
    }

    @Test
    fun pageLoading() = snapshotMatrix("courseware_page_loading") {
        CompositionLocalProvider(LocalInspectionMode provides true) { Page(CoursewarePageState.Loading, "3") }
    }

    @Test
    fun pageLocked() = snapshotMatrix("courseware_page_locked") {
        Page(CoursewarePageState.Locked("Hausaufgabe"), "11")
    }

    @Test
    fun pageError() = snapshotMatrix("courseware_page_error") {
        Page(CoursewarePageState.Failed(CoursewareFailure.Offline), "3")
    }

    /** A page without content and without sub-pages. */
    @Test
    fun pageEmpty() = snapshotMatrix("courseware_page_empty") {
        val element = tree(0).element("10")!!
        Page(CoursewarePageState.Loaded(CoursewarePage(element, emptyList()), stale = false), "10")
    }

    @Test
    fun pageTask() = snapshotMatrix("courseware_page_task") { Page(CoursewarePageState.Task("Hausaufgabe"), "11") }

    @Test
    fun pageGone() = snapshotMatrix("courseware_page_gone") { Page(CoursewarePageState.Gone, "7") }

    @Test
    fun pageHighContrast() = snapshotHighContrast("courseware_page_text") { Page(page("element-2.json"), "2") }

    /** On a tablet, two half-width sections share a row and a centred half stays in the middle. */
    @Test
    @Config(qualifiers = RobolectricDeviceQualifiers.MediumTablet)
    fun pageHalfWidthOnTablet() = snapshotMatrix("courseware_page_half_width_tablet") {
        val loaded = page("element-4.json") as CoursewarePageState.Loaded
        val widths = listOf(CoursewareWidth.Half, CoursewareWidth.Half, CoursewareWidth.HalfCenter)
        val containers = loaded.page.containers.mapIndexed { index, container ->
            container.copy(width = widths.getOrElse(index) { CoursewareWidth.Full })
        }
        Page(CoursewarePageState.Loaded(loaded.page.copy(containers = containers), stale = false), "4")
    }

    @androidx.compose.runtime.Composable
    private fun Page(pageState: CoursewarePageState, elementId: String, stale: Boolean = false) {
        val loaded = (pageState as? CoursewarePageState.Loaded)?.let { CoursewarePageState.Loaded(it.page, stale) }
        CoursewarePageScreen(
            state = CoursewareUiState(
                stack = listOf(CoursewareDestination.Page("1", elementId)),
                units = CoursewareUnitsState.Loaded(units, stale = false),
                tree = tree(0),
                page = loaded ?: pageState,
            ),
            elementId = elementId,
            handlers = PageHandlers(
                onBack = {},
                onGoTo = {},
                onOpenPage = {},
                onRetry = {},
                onOpenWeb = {},
                onOpenUnitInWeb = {},
                blocks = BlockHandlers(
                    instanceHosts = setOf("studip.example.org"),
                    images = null,
                    openExternal = {},
                    openBlubber = null,
                    openWeb = {},
                    openPage = {},
                    openFile = { _, _ -> },
                ),
            ),
        )
    }

    /** A third unit whose root page is not released yet, as in the iOS reference. */
    private val lockedUnit: CoursewareUnit
        get() = units[0].copy(
            id = "3",
            position = 2,
            title = "Projektarbeit",
            description = null,
            sequentialProgression = false,
            rootCanVisit = false,
        )

    private val units: List<CoursewareUnit> by lazy {
        CoursewareDecoder.units(data("units.json"), included("units.json"))
    }

    private fun tree(index: Int): CoursewareTree {
        val unit = units[index]
        val root = CoursewareElement(
            unit.rootId,
            unit.title,
            0,
            null,
            unit.rootCanVisit,
            CoursewarePurpose.Content,
            false,
        )
        return CoursewareDecoder.tree(unit.id, root, data("descendants-unit${index + 1}.json"), more = false)
    }

    private fun page(name: String): CoursewarePageState {
        val doc = document(name)
        val page: CoursewarePage = CoursewareDecoder.page(doc["data"]!!.jsonObject, included(name))!!
        return CoursewarePageState.Loaded(page, stale = false)
    }

    private fun document(name: String): JsonObject {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "settings.gradle.kts").isFile }
        val text = File(root, "core/src/test/resources/contract/courseware/$name").readText()
        return Json.parseToJsonElement(text).jsonObject
    }

    private fun data(name: String) = (document(name)["data"] as JsonArray).map { it.jsonObject }

    private fun included(name: String) = (document(name)["included"] as? JsonArray).orEmpty().map { it.jsonObject }
}
