// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.app.Application
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import de.studapp2.open.ui.theme.StudAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The floating tab bar speaks to screen readers as five tabs with their full
 * names, even where the visible label is shortened, and reports which one is
 * active.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "de")
class ShellBottomBarTest {

    @get:Rule
    val compose = createComposeRule()

    private val isTab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    @Test
    fun theShortCoursesLabelIsReadOutInFull() {
        val shell = ShellState()
        compose.setContent { StudAppTheme { ShellBottomBar(shell) } }
        // The short label is drawn but not read out.
        compose.onAllNodesWithText("Veranstalt.", useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithContentDescription("Veranstaltungen").assert(isTab).assertIsNotSelected()
    }

    @Test
    fun tappingATabSelectsIt() {
        val shell = ShellState()
        compose.setContent { StudAppTheme { ShellBottomBar(shell) } }
        compose.onNodeWithContentDescription("Aktuelles").assert(isTab).assertIsSelected()
        compose.onNodeWithContentDescription("Nachrichten").performClick()
        compose.onNodeWithContentDescription("Nachrichten").assertIsSelected()
        compose.onNodeWithContentDescription("Aktuelles").assertIsNotSelected()
        assertEquals(ShellState.TAB_MESSAGES, shell.selected)
    }
}
