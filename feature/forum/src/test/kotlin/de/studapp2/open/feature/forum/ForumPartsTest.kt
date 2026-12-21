// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.forum

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import de.studapp2.open.ui.theme.StudAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The forum's shared parts as a user sees them, English resources. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "en")
class ForumPartsTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the fallback leads to the website`() {
        var opened = 0
        compose.setContent { StudAppTheme { ForumWebFallback(onOpenWeb = { opened++ }) } }

        compose.onNodeWithTag("forum.fallback").assertIsDisplayed()
        compose.onNodeWithText(OPEN_WEB).performClick()

        assertEquals(1, opened)
    }

    @Test
    fun `the error offers another try and the website`() {
        var retried = 0
        var opened = 0
        compose.setContent { StudAppTheme { ForumError(onRetry = { retried++ }, onOpenWeb = { opened++ }) } }

        compose.onNodeWithText(RETRY).performClick()
        compose.onNodeWithText(OPEN_WEB).performClick()

        assertEquals(1, retried)
        assertEquals(1, opened)
    }

    @Test
    fun `the top bar and the course tile react to a tap`() {
        var back = 0
        var open = 0
        compose.setContent {
            StudAppTheme {
                Column {
                    ForumTopBar(title = "Forum", onBack = { back++ })
                    ForumCourseCard(onOpen = { open++ })
                }
            }
        }

        compose.onNodeWithContentDescription(BACK, substring = true).performClick()
        compose.onNodeWithTag("course.detail.card.forum").performClick()

        assertEquals(1, back)
        assertEquals(1, open)
    }

    private companion object {
        const val OPEN_WEB = "Open forum on the web"
        const val RETRY = "Try again"
        const val BACK = "Back"
    }
}
