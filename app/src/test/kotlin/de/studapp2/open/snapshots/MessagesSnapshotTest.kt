// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.snapshots

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.feature.messages.ComposeCallbacks
import de.studapp2.open.feature.messages.ComposeDraft
import de.studapp2.open.feature.messages.ComposeMessageContent
import de.studapp2.open.feature.messages.ComposePrefill
import de.studapp2.open.feature.messages.MessageBodyState
import de.studapp2.open.feature.messages.MessageDetailActions
import de.studapp2.open.feature.messages.MessageDetailContent
import de.studapp2.open.feature.messages.MessageFilter
import de.studapp2.open.feature.messages.MessagesActions
import de.studapp2.open.feature.messages.MessagesContent
import de.studapp2.open.feature.messages.MessagesUiState
import de.studapp2.open.feature.messages.RecipientSearchState
import de.studapp2.open.feature.messages.RecipientSearchUi
import de.studapp2.open.feature.messages.SendState
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Reference renders of the messages area beyond the tab root (that one is in
 * [TabRootSnapshotTest]): the list states, the detail and the composer.
 * Record with `recordRoborazziDebug`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = RobolectricDeviceQualifiers.Pixel5)
class MessagesSnapshotTest {

    private val actions = MessagesActions(
        onMessageClick = {},
        onRefresh = {},
        onMarkAllRead = {},
        onMarkSelectedRead = {},
        onFilterSelect = {},
        onCompose = {},
        onOpenSettings = {},
    )

    @Composable
    private fun List(
        state: MessagesUiState,
        unread: Int = 2,
        selection: Boolean = false,
        query: String = "",
    ) {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            MessagesContent(
                state = state,
                unread = unread,
                bulkProgress = null,
                actions = actions,
                initialSelectionMode = selection,
                initialQuery = query,
            )
        }
    }

    private val loaded = MessagesUiState.Loaded(SnapshotFixtures.messages, MessageFilter.Inbox)

    @Test
    fun loading() = snapshotMatrix("messages_loading") { List(MessagesUiState.Loading) }

    @Test
    fun empty() = snapshotMatrix("messages_empty") {
        List(MessagesUiState.Loaded(emptyList(), MessageFilter.Inbox), unread = 0)
    }

    @Test
    fun searchWithoutMatches() = snapshotMatrix("messages_search_empty") { List(loaded, query = "Mensa") }

    @Test
    fun error() = snapshotMatrix("messages_error") { List(MessagesUiState.Error) }

    @Test
    fun unsupported() = snapshotMatrix("messages_unsupported") { List(MessagesUiState.Unsupported) }

    @Test
    fun selection() = snapshotMatrix("messages_selection") { List(loaded, selection = true) }

    private val message = SnapshotFixtures.messages.first().copy(senderId = "u-1")

    private val detailActions = MessageDetailActions(
        onBack = {},
        onReply = {},
        onForward = {},
        onReport = {},
        onHideSender = {},
    )

    @Composable
    private fun Detail(body: MessageBodyState) {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            MessageDetailContent(
                message = message,
                body = body,
                actions = detailActions,
                sender = message.senderName,
            )
        }
    }

    @Test
    fun detail() = snapshotMatrix("message_detail") {
        Detail(
            MessageBodyState.Loaded(
                "<!--HTML--><p>Hello everyone,</p><p>on Tuesday the tutorial moves to <b>room 204</b>. " +
                    "Details are on the <a href=\"https://example.org\">course page</a>.</p>",
            ),
        )
    }

    @Test
    fun detailLoading() = snapshotMatrix("message_detail_loading") { Detail(MessageBodyState.Loading) }

    @Test
    fun detailFailed() = snapshotMatrix("message_detail_failed") { Detail(MessageBodyState.Failed) }

    private val callbacks = ComposeCallbacks(onClose = {}, onSend = {}, onDismissError = {})

    @Composable
    private fun Composer(
        prefill: ComposePrefill,
        sendState: SendState = SendState.Idle,
        query: String = "",
        search: RecipientSearchState = RecipientSearchState(),
        body: String? = null,
    ) {
        CompositionLocalProvider(LocalInspectionMode provides true) {
            val draft = ComposeDraft(prefill).apply { body?.let { this.body = it } }
            ComposeMessageContent(
                draft = draft,
                recipients = RecipientSearchUi(query = query, state = search, onQueryChange = {}, onAdd = {}),
                sendState = sendState,
                callbacks = callbacks,
            )
        }
    }

    @Test
    fun composeNew() = snapshotMatrix("message_compose_new") { Composer(ComposePrefill()) }

    @Test
    fun composeReply() = snapshotMatrix("message_compose_reply") {
        Composer(ComposePrefill.reply(message.copy(senderName = "Course office")), body = "Thank you!")
    }

    @Test
    fun composeSearch() = snapshotMatrix("message_compose_search") {
        Composer(
            ComposePrefill(),
            query = "lov",
            search = RecipientSearchState(query = "lov", results = listOf(user("u-1", "Ada Lovelace", "alovelace"))),
        )
    }

    @Test
    fun composeSending() = snapshotMatrix("message_compose_sending") {
        Composer(ComposePrefill.reply(message.copy(senderName = "Course office")), SendState.Sending, body = "Thanks")
    }

    private fun user(id: String, name: String, username: String) = UserProfile(
        id = id,
        username = username,
        fullName = name,
        firstName = "",
        lastName = "",
        email = null,
        avatarUrl = null,
        orgId = SnapshotFixtures.ORG,
    )
}
