// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.messages

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import de.studapp2.open.core.domain.Message
import de.studapp2.open.ui.theme.StudAppTheme

private const val PREVIEW_DATE = 1_789_000_000L

private val previewMessages = listOf(
    previewMessage("m1", "Room change for Tuesday", "Course office", isRead = false),
    previewMessage("m2", "Exam registration open", "Examination office", isRead = false),
    previewMessage("m3", "Slides uploaded", null, isRead = true),
)

private fun previewMessage(id: String, subject: String, sender: String?, isRead: Boolean) = Message(
    id = id,
    orgId = "org-1",
    subject = subject,
    body = "",
    senderId = null,
    senderName = sender,
    isRead = isRead,
    mkdate = PREVIEW_DATE,
)

private val previewActions = MessagesActions(
    onMessageClick = {},
    onRefresh = {},
    onMarkAllRead = {},
    onMarkSelectedRead = {},
    onFilterSelect = {},
    onCompose = {},
    onOpenSettings = {},
)

@Composable
private fun MessagesPreview(state: MessagesUiState, unread: Int = 0) {
    StudAppTheme {
        MessagesContent(state = state, unread = unread, bulkProgress = null, actions = previewActions)
    }
}

@Preview(name = "Loaded", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large font", showBackground = true, fontScale = 2f)
@Composable
private fun MessagesLoadedPreview() {
    MessagesPreview(MessagesUiState.Loaded(previewMessages, MessageFilter.Inbox), unread = 2)
}

@Preview(name = "Empty", showBackground = true)
@Composable
private fun MessagesEmptyPreview() {
    MessagesPreview(MessagesUiState.Loaded(emptyList(), MessageFilter.Unread))
}

@Preview(name = "Loading", showBackground = true)
@Composable
private fun MessagesLoadingPreview() {
    MessagesPreview(MessagesUiState.Loading)
}

@Preview(name = "Error", showBackground = true)
@Composable
private fun MessagesErrorPreview() {
    MessagesPreview(MessagesUiState.Error)
}

@Preview(name = "Unsupported", showBackground = true)
@Composable
private fun MessagesUnsupportedPreview() {
    MessagesPreview(MessagesUiState.Unsupported)
}
