// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.catalogue

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import de.studapp2.open.core.domain.CatalogueNode
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.feature.catalogue.CatalogueViewModel.SearchUiState
import de.studapp2.open.ui.theme.StudAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "en")
class CatalogueContentTest {
    @get:Rule
    val compose = createComposeRule()

    private val semester = Semester(
        id = "s1",
        title = "Summer term 2026",
        token = "SoSe26",
        begin = 0L,
        end = 1L,
        isCurrent = true,
        visible = true,
        orgId = "org",
    )
    private val course = Course(
        id = "c1",
        number = "INF-1",
        title = "Algorithms",
        subtitle = "Lecture",
        description = "<p>Sorting</p>",
        courseType = null,
        location = null,
        semesterId = "s1",
        orgId = "org",
    )
    private val emptyTree = CatalogueTree(emptyList(), emptyList(), emptyList(), loading = false, error = false)

    private fun show(
        query: String = "",
        search: CatalogueSearch = CatalogueSearch(SearchUiState.Idle, false),
        tree: CatalogueTree = emptyTree,
        actions: CatalogueActions = CatalogueActions(),
    ) {
        compose.setContent {
            StudAppTheme {
                CatalogueContent(
                    state = CatalogueState(
                        semesters = CatalogueSemesters(listOf(semester), semester.id, semester.title),
                        query = query,
                        search = search,
                        tree = tree,
                    ),
                    actions = actions,
                )
            }
        }
    }

    @Test
    fun `the tree opens nodes, courses and goes back`() {
        val entered = mutableListOf<String>()
        val opened = mutableListOf<String>()
        var back = 0
        show(
            tree = CatalogueTree(
                path = listOf(CatalogueNode("f", "Faculty", hasChildren = true)),
                nodes = listOf(CatalogueNode("i", "Institute", hasChildren = true)),
                courses = listOf(course),
                loading = false,
                error = false,
            ),
            actions = CatalogueActions(
                onEnterNode = { entered += it.id },
                onTreeBack = { back++ },
                onOpenCourse = { opened += it.id },
            ),
        )
        compose.onNodeWithText("Institute").performClick()
        compose.onNodeWithText("Algorithms").performClick()
        compose.onNodeWithContentDescription("Back to the parent level").performClick()
        assertEquals(listOf("i"), entered)
        assertEquals(listOf("c1"), opened)
        assertEquals(1, back)
    }

    @Test
    fun `an empty level says so`() {
        show()
        compose.onNodeWithText("Empty").assertIsDisplayed()
    }

    @Test
    fun `a failed level offers to try again`() {
        var retried = 0
        show(tree = emptyTree.copy(error = true), actions = CatalogueActions(onRetryTree = { retried++ }))
        compose.onNodeWithText("Try again").performClick()
        assertEquals(1, retried)
    }

    @Test
    fun `search results show the subtitle`() {
        show(query = "Alg", search = CatalogueSearch(SearchUiState.Results(listOf(course)), false))
        compose.onNodeWithText("Lecture").assertIsDisplayed()
    }

    @Test
    fun `a search without match names the query`() {
        show(query = "Quantum", search = CatalogueSearch(SearchUiState.Empty, false))
        compose.onNodeWithText("No results").assertIsDisplayed()
    }

    @Test
    fun `a failed search offers to try again`() {
        var retried = 0
        show(
            query = "Alg",
            search = CatalogueSearch(SearchUiState.Error, false),
            actions = CatalogueActions(onRetrySearch = { retried++ }),
        )
        compose.onNodeWithText("Try again").performClick()
        assertEquals(1, retried)
    }

    @Test
    fun `the semester menu picks a semester`() {
        val picked = mutableListOf<String>()
        show(actions = CatalogueActions(onSelectSemester = { picked += it }))
        compose.onNodeWithText("Summer term 2026").performClick()
        // The first match is the picker itself, the second the menu entry.
        compose.onAllNodesWithText("Summer term 2026")[1].performClick()
        assertEquals(listOf("s1"), picked)
    }

    @Test
    fun `the course page joins in Stud IP or shows the membership`() {
        var joined = 0
        compose.setContent {
            StudAppTheme {
                CatalogueCourseDetailScreen(
                    course = course,
                    onBack = {},
                    onOpenInStudIp = { joined++ },
                    semesterTitle = semester.title,
                )
            }
        }
        compose.onNodeWithText("Join in Stud.IP").performClick()
        compose.onNodeWithText("INF-1").assertIsDisplayed()
        assertEquals(1, joined)
    }

    @Test
    fun `members see the note instead of the button`() {
        compose.setContent {
            StudAppTheme {
                CatalogueCourseDetailScreen(course = course, onBack = {}, onOpenInStudIp = {}, isMember = true)
            }
        }
        compose.onNodeWithText("You take part").assertIsDisplayed()
    }
}
