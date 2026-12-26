// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.Message
import de.studapp2.open.ui.components.StudAppPrimaryButton
import de.studapp2.open.ui.components.StudAppRelativeTimestamp
import de.studapp2.open.ui.components.StudAppSelectionToggle
import de.studapp2.open.ui.components.WidgetCard
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.components.htmlToPlainText
import de.studapp2.open.ui.components.relativeTimeText
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

/** Soft cap: how many rows show before the "Load more" row reveals the rest (iOS: 5). */
private const val SOFT_ROW_LIMIT = 5

/**
 * The message cards with a soft cap, as on iOS: when not searching only the
 * newest [SOFT_ROW_LIMIT] rows show until "Mehr laden" reveals the rest. Once
 * everything loaded is visible, the same row reads older messages from the
 * cache while [hasOlder] says there are some.
 */
@Composable
internal fun MessageList(
    shown: List<Message>,
    searching: Boolean,
    currentUserId: String?,
    chrome: MessageSelection,
    actions: MessagesActions,
    hasOlder: Boolean,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val capped = !searching && !expanded && shown.size > SOFT_ROW_LIMIT
    val visible = if (capped) shown.take(SOFT_ROW_LIMIT) else shown
    // In selection mode the edit bar sits above the tab bar and takes the inset.
    val bottom = if (chrome.selectionMode) Spacing.s else bottomBarInset() + Spacing.s
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = Spacing.xs, bottom = bottom)) {
        items(visible, key = { it.id }) { msg ->
            MessageRow(
                msg = msg,
                sentByMe = currentUserId != null && msg.senderId == currentUserId,
                selection = chrome.takeIf { it.selectionMode },
                onClick = { actions.onMessageClick(msg) },
            )
        }
        val loadMore = loadMoreAction(capped, hasOlder && !searching, { expanded = true }, actions.onLoadOlder)
        if (loadMore != null) {
            item(key = "load-more") { LoadMoreRow(onClick = loadMore) }
        }
    }
}

/** Reveals the capped rows first, then reads older messages; null when there is nothing more. */
private fun loadMoreAction(
    capped: Boolean,
    canLoadOlder: Boolean,
    expand: () -> Unit,
    loadOlder: () -> Unit,
): (() -> Unit)? = when {
    capped -> expand
    canLoadOlder -> loadOlder
    else -> null
}

/** Selection state a row needs: whether selection mode is on and which ids are picked. */
internal interface MessageSelection {
    val selectionMode: Boolean

    fun isSelected(id: String): Boolean
}

/** Solid brand "Mehr laden" button as the last list cell (iOS: ellipsis glyph, white label). */
@Composable
private fun LoadMoreRow(onClick: () -> Unit) {
    StudAppPrimaryButton(
        text = stringResource(R.string.messages_load_more),
        onClick = onClick,
        leadingIcon = Icons.Default.MoreHoriz,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.l, vertical = Spacing.s),
    )
}

/**
 * One inbox card, like the iOS `MessageListRow`: unread dot (kept as a spacer
 * when read), subject in two lines (semibold while unread), the sender's
 * name (not on the user's own messages), the plain-text snippet when there is
 * one, the relative time, and a chevron. A message the
 * user sent never reads as unread. In selection mode a check circle sits in
 * front of the card and a tap toggles it.
 */
@Composable
private fun MessageRow(
    msg: Message,
    sentByMe: Boolean,
    selection: MessageSelection?,
    onClick: () -> Unit,
) {
    val asRead = sentByMe || msg.isRead
    val isSelected = selection?.isSelected(msg.id) == true
    val status = stringResource(if (asRead) R.string.message_read else R.string.message_unread)
    val openLabel = stringResource(UiR.string.ui_a11y_open_message)
    val sender = msg.senderName?.takeIf { !sentByMe && it.isNotBlank() }
    val subject = msg.subject.ifBlank { stringResource(R.string.message_no_subject) }
    val time = relativeTimeText(msg.mkdate)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.l, vertical = Spacing.xs)
            .clickable(
                onClickLabel = if (selection == null) openLabel else null,
                role = Role.Button,
                onClick = onClick,
            )
            // One element for screen readers: subject, sender and time, then read or unread.
            .clearAndSetSemantics {
                contentDescription = listOfNotNull(subject, sender, time).joinToString(", ")
                stateDescription = status
                if (selection != null) selected = isSelected
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        if (selection != null) StudAppSelectionToggle(isSelected = isSelected)
        WidgetCard(
            cornerRadius = Radius.listRow,
            shadowElevation = 2.dp,
            modifier = Modifier.weight(1f),
        ) {
            MessageRowBody(msg = msg, sender = sender, asRead = asRead)
        }
    }
}

@Composable
private fun MessageRowBody(msg: Message, sender: String?, asRead: Boolean) {
    val colors = studAppColors()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        // Dot for unread, transparent spacer when read: the subjects stay aligned.
        Box(
            Modifier
                .padding(top = Spacing.s)
                .size(10.dp)
                .background(if (asRead) Color.Transparent else colors.accent, CircleShape),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(
                text = msg.subject.ifBlank { stringResource(R.string.message_no_subject) },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (asRead) FontWeight.Normal else FontWeight.SemiBold,
                color = colors.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (sender != null) {
                Text(
                    text = sender,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val snippet = remember(msg.body) { htmlToPlainText(msg.body).trim() }
            if (snippet.isNotEmpty()) {
                Text(
                    text = snippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StudAppRelativeTimestamp(epochSeconds = msg.mkdate)
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.onSurfaceVariant.copy(alpha = CHEVRON_ALPHA),
            modifier = Modifier.padding(top = Spacing.xxs).size(20.dp),
        )
    }
}

/** iOS draws the chevron in the tertiary label colour, a dimmed secondary. */
private const val CHEVRON_ALPHA = 0.6f
