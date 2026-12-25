// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberTimelineRow
import de.studapp2.open.feature.blubber.BlubberChannelActions
import de.studapp2.open.feature.blubber.BlubberChannelContent
import de.studapp2.open.feature.blubber.BlubberChannelUiState
import de.studapp2.open.feature.blubber.BlubberRowCallbacks
import de.studapp2.open.ui.theme.StudAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Where a channel opens, and what it shows when it could not be loaded. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "en-w411dp-h891dp")
class BlubberOpenPositionTest {

    @get:Rule
    val compose = createComposeRule()

    private fun show(
        state: BlubberChannelUiState,
        actions: BlubberChannelActions = BlubberChannelActions(onBack = {}),
    ) = compose.setContent {
        StudAppTheme {
            BlubberChannelContent(
                state = state,
                thread = null,
                draft = "",
                isEditing = false,
                scrollTarget = null,
                backTitle = "Blubber",
                actions = actions,
                rowCallbacks = BlubberRowCallbacks(onEdit = {}, onDelete = {}, onRetry = {}, onDiscard = {}),
            )
        }
    }

    @Test
    fun `a channel with older messages opens on its unread divider`() {
        val read = (1..READ).map { comment("read $it") }
        val unread = (1..UNREAD).map { comment("unread $it") }
        show(
            BlubberChannelUiState(
                rows = read + BlubberTimelineRow.UnreadDivider(UNREAD) + unread,
                hasLoadedOnce = true,
                historyExhausted = false,
            ),
        )
        compose.waitForIdle()

        compose.onNodeWithText("unread 1").assertIsDisplayed()
        compose.onNodeWithText("read $READ").assertIsNotDisplayed()
    }

    @Test
    fun `a channel that could not be loaded offers a retry`() {
        var retries = 0
        show(
            BlubberChannelUiState(hasLoadedOnce = true, loadFailed = true),
            BlubberChannelActions(onBack = {}, onRetryLoad = { retries++ }),
        )

        compose.onNodeWithText("Try again").performClick()

        compose.runOnIdle { assertEquals(1, retries) }
    }

    private fun comment(text: String) = BlubberTimelineRow.Comment(
        BlubberComment(
            id = text,
            orgId = "org",
            threadId = "t",
            authorId = "u-$text",
            authorName = "Loretta Textor",
            bodyHtml = text,
            bodyPlain = text,
            contentRaw = text,
            isWritable = false,
            mkdate = 1_750_000_000L,
            chdate = 1_750_000_000L,
        ),
    )

    private companion object {
        const val READ = 10
        const val UNREAD = 30
    }
}
