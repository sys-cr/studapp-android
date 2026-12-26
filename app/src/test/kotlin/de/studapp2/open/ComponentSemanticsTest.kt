// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.app.Application
import android.provider.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performImeAction
import androidx.test.core.app.ApplicationProvider
import de.studapp2.open.ui.components.StudAppBulkProgressOverlay
import de.studapp2.open.ui.components.StudAppListRow
import de.studapp2.open.ui.components.StudAppSearchField
import de.studapp2.open.ui.components.blubber.BlubberComposer
import de.studapp2.open.ui.theme.StudAppTheme
import de.studapp2.open.ui.theme.rememberReduceMotion
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the shared components tell a screen reader, and how they follow the system's settings. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "en")
class ComponentSemanticsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `a filled search field keeps its name, and the search key gives the list its room`() {
        var hidden = 0
        val keyboard = object : SoftwareKeyboardController {
            override fun show() = Unit
            override fun hide() {
                hidden++
            }
        }
        compose.setContent {
            StudAppTheme {
                CompositionLocalProvider(LocalSoftwareKeyboardController provides keyboard) {
                    StudAppSearchField("algebra", {}, placeholder = "Search courses", clearContentDescription = "Clear")
                }
            }
        }

        compose.onNodeWithContentDescription("Search courses").performImeAction()

        compose.runOnIdle { assertEquals(1, hidden) }
    }

    @Test
    fun `a started chat message keeps the name of its field`() {
        compose.setContent {
            StudAppTheme { BlubberComposer("Hello", {}, placeholder = "Message", sendLabel = "Send", onSend = {}) }
        }

        compose.onNodeWithContentDescription("Message").assertTextEquals("Hello")
    }

    @Test
    fun `a row to choose from says whether it is chosen`() {
        compose.setContent {
            StudAppTheme {
                StudAppListRow(title = "Ada", isNavigable = false, isSelected = true, onClick = {})
                StudAppListRow(title = "Grace", isNavigable = false, isSelected = false, onClick = {})
                StudAppListRow(title = "Leave", onClick = {})
            }
        }

        compose.onNodeWithText("Ada").assertIsSelected()
        compose.onNodeWithText("Grace").assertIsNotSelected()
        compose.onNodeWithText("Leave").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Selected))
    }

    @Test
    fun `the progress overlay announces itself with its share`() {
        compose.setContent { StudAppTheme { StudAppBulkProgressOverlay(title = "5 of 20", progress = 0.25f) } }

        compose.onNodeWithContentDescription("5 of 20")
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.ProgressBarRangeInfo,
                    ProgressBarRangeInfo(0.25f, 0f..1f),
                ),
            )
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    @Test
    fun `turning animations off reaches a screen that is already open`() {
        val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
        compose.setContent { Text(if (rememberReduceMotion()) "still" else "moving") }
        compose.onNodeWithText("moving").assertExists()

        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)

        compose.onNodeWithText("still").assertExists()
    }
}
