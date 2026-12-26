// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import de.studapp2.open.core.domain.HomeWidgetSetting
import de.studapp2.open.ui.theme.StudAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Arranging the home widgets, and which changes ask before the chats go. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "en-w411dp-h1200dp")
class HomeWidgetEditingTest {

    @get:Rule
    val compose = createComposeRule()

    private val persisted = mutableListOf<List<HomeWidgetSetting>>()
    private var removals = 0

    private fun showSheet(config: List<HomeWidgetSetting>) = compose.setContent {
        StudAppTheme {
            HomeWidgetAddSheet(
                config = config,
                mensaAvailable = true,
                forumAvailable = true,
                blubberAvailable = true,
                onPersist = { persisted += it },
                onBlubberRemoved = { removals++ },
                onDismiss = {},
            )
        }
    }

    @Test
    fun `resetting with the Blubber tile shown asks before the chats are deleted`() {
        showSheet(DEFAULT_HOME_WIDGETS.withVisibility(WIDGET_BLUBBER, true))

        compose.onNodeWithText(RESET).performScrollTo().performClick()
        assertTrue(persisted.isEmpty())
        assertEquals(0, removals)

        compose.onNodeWithText("Remove and delete data").performClick()
        assertEquals(listOf(DEFAULT_HOME_WIDGETS), persisted)
        assertEquals(1, removals)
    }

    @Test
    fun `resetting without the Blubber tile asks nothing`() {
        assertFalse(DEFAULT_HOME_WIDGETS.first { it.key == WIDGET_BLUBBER }.visible)
        showSheet(DEFAULT_HOME_WIDGETS)

        compose.onNodeWithText(RESET).performScrollTo().performClick()

        assertEquals(listOf(DEFAULT_HOME_WIDGETS), persisted)
        assertEquals(0, removals)
    }

    @Test
    fun `a widget dragged past its neighbour is saved in its new place`() {
        val committed = mutableListOf<List<String>>()
        var recompositions by mutableStateOf(0)
        compose.setContent {
            StudAppTheme {
                val round = recompositions
                HomeReorderList(
                    keys = listOf(WIDGET_SCHEDULE, WIDGET_FILES, WIDGET_MESSAGES),
                    onCommit = { committed += it },
                ) { key -> Text("$key $round") }
            }
        }

        val row = compose.onNodeWithContentDescription("Upcoming events")
        row.performTouchInput {
            down(Offset(right - HANDLE_INSET, centerY))
            repeat(STEPS) { moveBy(Offset(0f, height * 1.2f / STEPS)) }
        }
        recompositions++
        compose.waitForIdle()
        row.performTouchInput { up() }

        compose.runOnIdle {
            assertEquals(listOf(listOf(WIDGET_FILES, WIDGET_SCHEDULE, WIDGET_MESSAGES)), committed)
        }
    }

    private companion object {
        const val RESET = "Reset to default"
        const val HANDLE_INSET = 20f
        const val STEPS = 12
    }
}
