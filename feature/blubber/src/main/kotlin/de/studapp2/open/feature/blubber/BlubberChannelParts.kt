// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberMediaPolicy
import de.studapp2.open.core.domain.blubber.BlubberOutboxItem
import de.studapp2.open.core.domain.blubber.BlubberOutboxState
import de.studapp2.open.ui.components.StudAppHeaderActionMenu
import de.studapp2.open.ui.components.StudAppMenuItem
import de.studapp2.open.ui.components.StudAppRichText
import de.studapp2.open.ui.components.blubber.BlubberBubbleLabels
import de.studapp2.open.ui.components.blubber.BlubberMessageBubble
import de.studapp2.open.ui.components.blubber.BlubberMessageImages
import de.studapp2.open.ui.components.blubber.BlubberPersonAvatar
import de.studapp2.open.ui.components.blubber.BlubberSendState
import de.studapp2.open.ui.components.htmlToPlainText
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

/** Title bar of an open channel with its actions. */
@Composable
internal fun BlubberChannelHeader(
    title: String,
    isFollowed: Boolean,
    isPrivate: Boolean,
    onBack: () -> Unit,
    onToggleFollow: () -> Unit,
    onSearch: () -> Unit,
    onParticipants: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = Spacing.s, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.blubber_close),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = Spacing.xs),
        )
        StudAppHeaderActionMenu(contentDescription = stringResource(R.string.blubber_menu)) { dismiss ->
            StudAppMenuItem(
                icon = Icons.Filled.Search,
                text = stringResource(R.string.blubber_channel_search),
                onClick = {
                    dismiss()
                    onSearch()
                },
            )
            if (isPrivate) {
                StudAppMenuItem(
                    icon = Icons.Filled.People,
                    text = stringResource(R.string.blubber_participants_title),
                    onClick = {
                        dismiss()
                        onParticipants()
                    },
                )
            }
            StudAppMenuItem(
                icon = if (isFollowed) Icons.Filled.NotificationsOff else Icons.Filled.Notifications,
                text = stringResource(
                    if (isFollowed) R.string.blubber_channel_unfollow else R.string.blubber_channel_follow,
                ),
                onClick = {
                    dismiss()
                    onToggleFollow()
                },
            )
        }
    }
}

/**
 * One stored message. Long-pressing an own message offers edit and delete;
 * someone else's offers reporting it to the institution and hiding its author.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BlubberCommentBubble(
    comment: BlubberComment,
    context: BlubberBubbleContext,
    callbacks: BlubberRowCallbacks,
) {
    val colors = studAppColors()
    val imageLabel = stringResource(R.string.blubber_media_image)
    val isOwn = comment.authorId == context.currentUserId
    val isOthers = !isOwn && !comment.authorId.isNullOrBlank()
    var menuOpen by remember { mutableStateOf(false) }
    val images = remember(comment.bodyHtml, context.mediaHost) {
        BlubberMediaPolicy.imageSources(comment.bodyHtml)
            .filter { BlubberMediaPolicy.isLoadable(it, context.mediaHost) }
    }
    val appContext = LocalContext.current
    Box(
        Modifier.combinedClickable(
            onClick = {},
            onLongClick = { menuOpen = true },
        ),
    ) {
        BlubberMessageBubble(
            authorName = comment.authorName,
            timestampText = timeText(comment.mkdate),
            isOwn = isOwn,
            labels = bubbleLabels(),
            avatar = { BlubberPersonAvatar(name = comment.authorName) },
            media = if (images.isEmpty()) {
                null
            } else {
                { BlubberMessageImages(urls = images, contentDescription = imageLabel) }
            },
        ) {
            StudAppRichText(
                html = comment.bodyHtml,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = if (isOwn) Color.White else colors.onBackground,
                ),
                linkColor = if (isOwn) Color.White else colors.accentOnSoft,
            )
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            // Copy the message text, as the text selection does on iOS.
            StudAppMenuItem(
                icon = Icons.Filled.ContentCopy,
                text = stringResource(R.string.blubber_bubble_copy),
                onClick = {
                    menuOpen = false
                    copyPlainText(appContext, htmlToPlainText(comment.bodyHtml))
                },
            )
            if (comment.isWritable) {
                StudAppMenuItem(
                    icon = Icons.Filled.Edit,
                    text = stringResource(R.string.blubber_bubble_edit),
                    onClick = {
                        menuOpen = false
                        callbacks.onEdit(comment)
                    },
                )
                StudAppMenuItem(
                    icon = Icons.Filled.Delete,
                    text = stringResource(R.string.blubber_bubble_delete),
                    onClick = {
                        menuOpen = false
                        callbacks.onDelete(comment)
                    },
                )
            }
            if (isOthers) BlubberModerationItems(comment, context.canReport, callbacks) { menuOpen = false }
        }
    }
}

/** Report (only with a support address) and hide, for someone else's message. */
@Composable
private fun BlubberModerationItems(
    comment: BlubberComment,
    canReport: Boolean,
    callbacks: BlubberRowCallbacks,
    dismiss: () -> Unit,
) {
    if (canReport) {
        StudAppMenuItem(
            icon = Icons.Filled.Flag,
            text = stringResource(UiR.string.ui_ugc_report),
            onClick = {
                dismiss()
                callbacks.onReport(comment)
            },
        )
    }
    StudAppMenuItem(
        icon = Icons.Filled.VisibilityOff,
        text = stringResource(UiR.string.ui_ugc_hide_person),
        onClick = {
            dismiss()
            callbacks.onHideAuthor(comment)
        },
    )
}

/** A message of the user that the server has not confirmed yet. */
@Composable
internal fun BlubberOutboxBubble(item: BlubberOutboxItem, callbacks: BlubberRowCallbacks) {
    val failed = item.state is BlubberOutboxState.Failed
    BlubberMessageBubble(
        authorName = null,
        timestampText = timeText(item.createdAt),
        isOwn = true,
        labels = bubbleLabels(),
        sendState = if (failed) BlubberSendState.Failed else BlubberSendState.Sending,
        onRetry = { callbacks.onRetry(item) },
        onDiscard = { callbacks.onDiscard(item) },
    ) {
        Text(text = item.content, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun bubbleLabels() = BlubberBubbleLabels(
    sending = stringResource(R.string.blubber_bubble_sending),
    failed = stringResource(R.string.blubber_bubble_failed),
    retry = stringResource(R.string.blubber_bubble_retry),
    discard = stringResource(R.string.blubber_bubble_discard),
)

private fun copyPlainText(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(sensitivePlainText(text))
}

/**
 * The clip for [text], marked as sensitive. From Android 13 on the system
 * shows a preview of what was copied; a chat message is not for whoever is
 * looking at the screen, so the preview stays out.
 */
internal fun sensitivePlainText(text: String): ClipData =
    ClipData.newPlainText(null, text).apply {
        description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
