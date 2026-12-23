// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.studapp2.open.core.domain.blubber.BlubberContextType
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.feature.blubber.BlubberChannelItem
import de.studapp2.open.feature.blubber.BlubberListActions
import de.studapp2.open.feature.blubber.BlubberListContent
import de.studapp2.open.feature.blubber.BlubberListSection
import de.studapp2.open.feature.blubber.BlubberListUiState
import de.studapp2.open.ui.components.blubber.BlubberBubbleLabels
import de.studapp2.open.ui.components.blubber.BlubberComposer
import de.studapp2.open.ui.components.blubber.BlubberGapRow
import de.studapp2.open.ui.components.blubber.BlubberMessageBubble
import de.studapp2.open.ui.components.blubber.BlubberPersonAvatar
import de.studapp2.open.ui.components.blubber.BlubberSendState
import de.studapp2.open.ui.components.blubber.BlubberUnreadDivider
import de.studapp2.open.ui.theme.StudAppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs the Android accessibility checks - touch target size, contrast, labels -
 * over the chat surfaces in both themes. Any finding fails the test.
 *
 * The surfaces are rendered directly rather than reached through the app,
 * because getting there needs a signed-in session; what is checked here is the
 * same composition the app shows.
 */
@RunWith(AndroidJUnit4::class)
class BlubberA11yTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun conversationListPassesAccessibilityChecks() = check(darkTheme = false) { ConversationList() }

    @Test
    fun conversationListInDarkPassesAccessibilityChecks() = check(darkTheme = true) { ConversationList() }

    @Test
    fun channelPassesAccessibilityChecks() = check(darkTheme = false) { Channel() }

    @Test
    fun channelInDarkPassesAccessibilityChecks() = check(darkTheme = true) { Channel() }

    private fun check(darkTheme: Boolean, content: @Composable () -> Unit) {
        composeRule.setContent {
            StudAppTheme(darkTheme = darkTheme) { content() }
        }
        composeRule.enableAccessibilityChecks()
        composeRule.waitForIdle()
        composeRule.onRoot().tryPerformAccessibilityChecks()
    }

    @Composable
    private fun ConversationList() {
        BlubberListContent(
            state = BlubberListUiState.Loaded(sections()),
            searchText = "",
            searchResults = null,
            actions = BlubberListActions(
                onChannelClick = {},
                onSearchChange = {},
                onClearSearch = {},
                onRefresh = {},
                onNewChat = {},
                onClose = {},
            ),
        )
    }

    @Composable
    private fun Channel() {
        Column {
            BlubberGapRow(title = "Ältere Nachrichten laden", onClick = {}, periodText = "14. Mai bis 2. Juni")
            BlubberUnreadDivider(text = "3 neue Nachrichten")
            BlubberMessageBubble(
                authorName = "Kira Striebitz",
                timestampText = "10:24",
                isOwn = false,
                labels = LABELS,
                avatar = { BlubberPersonAvatar(name = "Kira Striebitz") },
            ) {
                Text("Die Folien zu Kapitel 7 sind online.")
            }
            BlubberMessageBubble(
                authorName = null,
                timestampText = "10:31",
                isOwn = true,
                labels = LABELS,
            ) {
                Text("Danke, das hat geholfen!")
            }
            BlubberMessageBubble(
                authorName = null,
                timestampText = "10:33",
                isOwn = true,
                labels = LABELS,
                sendState = BlubberSendState.Failed,
                onRetry = {},
                onDiscard = {},
            ) {
                Text("Kommt die Übung am Freitag?")
            }
            BlubberComposer(
                text = "",
                onTextChange = {},
                placeholder = "Nachricht schreiben",
                sendLabel = "Senden",
                onSend = {},
            )
        }
    }

    private fun sections() = listOf(
        BlubberListSection(
            contextType = BlubberContextType.PUBLIC,
            items = listOf(item(BlubberThread.GLOBAL_STREAM_ID, BlubberContextType.PUBLIC, unread = 0)),
        ),
        BlubberListSection(
            contextType = BlubberContextType.PRIVATE,
            items = listOf(item("t2", BlubberContextType.PRIVATE, unread = 3)),
        ),
        BlubberListSection(
            contextType = BlubberContextType.COURSE,
            items = listOf(item("t3", BlubberContextType.COURSE, unread = 0)),
        ),
        BlubberListSection(
            contextType = BlubberContextType.INSTITUTE,
            items = listOf(item("t4", BlubberContextType.INSTITUTE, unread = 12)),
        ),
    )

    private fun item(id: String, kind: BlubberContextType, unread: Int) = BlubberChannelItem(
        thread = BlubberThread(
            id = id,
            orgId = "demo",
            contextType = kind,
            contextId = null,
            name = "Kanal $id",
            bodyHtml = null,
            isCommentable = true,
            isWritable = false,
            isFollowed = false,
            latestActivity = START,
            mkdate = START,
            chdate = START,
        ),
        unreadCount = unread,
        previewText = "Die Folien zu Kapitel 7 sind online.",
        colorGroup = null,
    )

    private companion object {
        const val START = 1_750_000_000L
        val LABELS = BlubberBubbleLabels(
            sending = "Wird gesendet",
            failed = "Nicht gesendet",
            retry = "Erneut senden",
            discard = "Verwerfen",
        )
    }
}
