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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberMediaPolicy
import de.studapp2.open.core.domain.blubber.BlubberOutboxItem
import de.studapp2.open.core.domain.blubber.BlubberOutboxState
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppHeaderActionMenu
import de.studapp2.open.ui.components.StudAppMainNavBar
import de.studapp2.open.ui.components.StudAppMenuItem
import de.studapp2.open.ui.components.StudAppRichText
import de.studapp2.open.ui.components.blubber.BlubberBubbleLabels
import de.studapp2.open.ui.components.blubber.BlubberImageLabels
import de.studapp2.open.ui.components.blubber.BlubberImageSource
import de.studapp2.open.ui.components.blubber.BlubberMessageBubble
import de.studapp2.open.ui.components.blubber.BlubberMessageImages
import de.studapp2.open.ui.components.blubber.BlubberPersonAvatar
import de.studapp2.open.ui.components.blubber.BlubberSendState
import de.studapp2.open.ui.components.htmlToPlainText
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

/** Title bar of an open channel: the way back, the channel's name and its actions. */
@Composable
internal fun BlubberChannelHeader(
    title: String,
    backTitle: String,
    isFollowed: Boolean,
    isPrivate: Boolean,
    canReport: Boolean,
    actions: BlubberChannelActions,
) {
    StudAppMainNavBar(
        title = title,
        leading = {
            StudAppBackButton(title = backTitle, contentDescription = backTitle, onClick = actions.onBack)
        },
        trailing = {
            StudAppHeaderActionMenu(contentDescription = stringResource(R.string.blubber_channel_menu)) { dismiss ->
                BlubberChannelMenuItems(isFollowed, isPrivate, canReport, actions, dismiss)
            }
        },
    )
}

/** Search, people (private chats only), notifications, report: in the iOS order. */
@Composable
private fun BlubberChannelMenuItems(
    isFollowed: Boolean,
    isPrivate: Boolean,
    canReport: Boolean,
    actions: BlubberChannelActions,
    dismiss: () -> Unit,
) {
    fun run(action: () -> Unit): () -> Unit = {
        dismiss()
        action()
    }
    StudAppMenuItem(
        icon = Icons.Outlined.Search,
        text = stringResource(R.string.blubber_channel_search),
        onClick = run(actions.onSearch),
    )
    if (isPrivate) {
        StudAppMenuItem(
            icon = Icons.Outlined.People,
            text = stringResource(R.string.blubber_participants_title),
            onClick = run(actions.onParticipants),
        )
    }
    StudAppMenuItem(
        icon = if (isFollowed) Icons.Outlined.NotificationsOff else Icons.Outlined.Notifications,
        text = stringResource(if (isFollowed) R.string.blubber_channel_unfollow else R.string.blubber_channel_follow),
        onClick = run(actions.onToggleFollow),
    )
    if (canReport) {
        StudAppMenuItem(
            icon = Icons.Outlined.Feedback,
            text = stringResource(R.string.blubber_channel_report),
            onClick = run(actions.onReportChannel),
        )
    }
}

/**
 * One stored message. A long press offers what iOS puts in the context menu:
 * edit and delete on an own message, report and hide on someone else's. Copying
 * the text comes first, standing in for the text selection of iOS.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BlubberCommentBubble(
    comment: BlubberComment,
    context: BlubberBubbleContext,
    callbacks: BlubberRowCallbacks,
) {
    val colors = studAppColors()
    val isOwn = comment.authorId == context.currentUserId
    var menuOpen by remember { mutableStateOf(false) }
    val images = remember(comment.bodyHtml, context.mediaHost) {
        BlubberMediaPolicy.imageSources(comment.bodyHtml)
            .map {
                BlubberImageSource(
                    url = it,
                    isLoadable = BlubberMediaPolicy.isLoadable(it, context.mediaHost),
                    isOpenable = BlubberMediaPolicy.isOpenable(it),
                )
            }
    }
    val appContext = LocalContext.current
    val menuItems = bubbleMenuItems(comment, context, callbacks) {
        copyPlainText(appContext, htmlToPlainText(comment.bodyHtml))
    }
    Box(
        Modifier.combinedClickable(
            onClick = {},
            onLongClickLabel = stringResource(R.string.blubber_bubble_menu),
            onLongClick = { menuOpen = true },
        ),
    ) {
        BlubberMessageBubble(
            authorName = comment.authorName,
            timestampText = timeText(comment.mkdate),
            isOwn = isOwn,
            labels = bubbleLabels(),
            avatar = { BlubberAuthorAvatar(comment, context.mediaHost) },
            media = if (images.isEmpty()) {
                null
            } else {
                { BlubberMessageImages(images = images, labels = imageLabels(), onOpen = callbacks.onOpenImage) }
            },
            accessibilityActions = menuItems.map { item ->
                CustomAccessibilityAction(item.label) {
                    item.action()
                    true
                }
            },
        ) {
            StudAppRichText(
                html = comment.bodyHtml,
                style = MaterialTheme.typography.bodyLarge.copy(
                    color = if (isOwn) Color.White else colors.onBackground,
                ),
                linkColor = if (isOwn) Color.White else colors.accentOnSoft,
            )
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            menuItems.forEach { item ->
                StudAppMenuItem(
                    icon = item.icon,
                    text = item.label,
                    destructive = item.destructive,
                    onClick = {
                        menuOpen = false
                        item.action()
                    },
                )
            }
        }
    }
}

/** One entry of a message's long-press menu. */
private data class BlubberBubbleMenuItem(
    val label: String,
    val icon: ImageVector,
    val action: () -> Unit,
    val destructive: Boolean = false,
)

/** Copy; edit and delete on an own message; report and hide on someone else's. */
@Composable
private fun bubbleMenuItems(
    comment: BlubberComment,
    context: BlubberBubbleContext,
    callbacks: BlubberRowCallbacks,
    onCopy: () -> Unit,
): List<BlubberBubbleMenuItem> {
    // Only once it is known who is reading, so nobody hides or reports themselves.
    val isForeign = context.currentUserId.isNotEmpty() &&
        !comment.authorId.isNullOrBlank() &&
        comment.authorId != context.currentUserId
    val copy = stringResource(R.string.blubber_bubble_copy)
    val edit = stringResource(R.string.blubber_bubble_edit)
    val delete = stringResource(R.string.blubber_bubble_delete)
    val report = stringResource(UiR.string.ui_ugc_report)
    val hide = stringResource(UiR.string.ui_ugc_hide_person)
    return buildList {
        add(BlubberBubbleMenuItem(copy, Icons.Outlined.ContentCopy, onCopy))
        if (comment.isWritable) {
            add(BlubberBubbleMenuItem(edit, Icons.Outlined.Edit, { callbacks.onEdit(comment) }))
            add(BlubberBubbleMenuItem(delete, Icons.Outlined.Delete, { callbacks.onDelete(comment) }, true))
        }
        if (isForeign && context.canReport) {
            add(BlubberBubbleMenuItem(report, Icons.Outlined.Feedback, { callbacks.onReport(comment) }))
        }
        if (isForeign) {
            add(BlubberBubbleMenuItem(hide, Icons.Outlined.VisibilityOff, { callbacks.onHideAuthor(comment) }))
        }
    }
}

/**
 * The author's picture when it lives on the institution's own host, the
 * initials otherwise: a picture from anywhere else would tell a third party
 * who read the message and when.
 */
@Composable
private fun BlubberAuthorAvatar(comment: BlubberComment, mediaHost: String) {
    val url = comment.authorAvatarUrl?.takeIf { BlubberMediaPolicy.isLoadable(it, mediaHost) }
    BlubberPersonAvatar(name = comment.authorName, imageUrl = url)
}

@Composable
private fun imageLabels() = BlubberImageLabels(
    image = stringResource(R.string.blubber_media_image),
    external = stringResource(R.string.blubber_media_external),
    open = stringResource(R.string.blubber_media_open),
)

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
        Text(text = item.content, style = MaterialTheme.typography.bodyLarge)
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
