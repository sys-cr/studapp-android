// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.ContentReport
import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberContextType
import de.studapp2.open.core.domain.blubber.BlubberRange
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.core.domain.blubber.BlubberTimelineRow
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppErrorState
import de.studapp2.open.ui.components.StudAppHidePersonDialog
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.blubber.BlubberComposer
import de.studapp2.open.ui.components.blubber.BlubberGapRow
import de.studapp2.open.ui.components.blubber.BlubberUnreadDivider
import de.studapp2.open.ui.components.blubber.KeepDraft
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.components.contentReporter
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * One open channel, wired to its screen model.
 *
 * @param viewModel Supplies the messages and keeps them current.
 * @param onBack Leaves the channel.
 * @param backTitle Caption of the way back: where it leads.
 * @param modifier Layout modifier.
 */
@Composable
fun BlubberChannelScreen(
    viewModel: BlubberChannelViewModel,
    onBack: () -> Unit,
    backTitle: String,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val thread by viewModel.thread.collectAsStateWithLifecycle()
    val scrollTarget by viewModel.scrollTarget.collectAsStateWithLifecycle()
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val editing by viewModel.editingComment.collectAsStateWithLifecycle()
    var pendingDeletionId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingHideId by rememberSaveable { mutableStateOf<String?>(null) }
    var showsSearch by rememberSaveable { mutableStateOf(false) }
    var showsParticipants by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val report = contentReporter(state.reportTo)
    KeepDraft(viewModel.newMessage, onRestore = viewModel::onDraftChange)

    // Rotation disposes this effect too; closing then would mark the channel
    // read, trim it and restart everything. Only a real leave closes it, and
    // open() on an already open channel does nothing.
    DisposableEffect(viewModel) {
        viewModel.open()
        onDispose { if (context.findActivity()?.isChangingConfigurations != true) viewModel.close() }
    }
    LifecycleStartEffect(viewModel) {
        viewModel.resume()
        onStopOrDispose { viewModel.pause() }
    }
    BackHandler(onBack = onBack)

    BlubberChannelContent(
        state = state,
        thread = thread,
        draft = draft,
        isEditing = editing != null,
        scrollTarget = scrollTarget,
        backTitle = backTitle,
        actions = BlubberChannelActions(
            onBack = onBack,
            onSearch = { showsSearch = true },
            onParticipants = { showsParticipants = true },
            onToggleFollow = viewModel::toggleFollow,
            onReportChannel = {
                report(
                    ContentReport.Item(
                        kind = ContentReport.Kind.BLUBBER_THREAD,
                        itemId = thread?.id.orEmpty(),
                        containerId = null,
                        createdAt = thread?.mkdate ?: 0L,
                    ),
                )
            },
            onDraftChange = viewModel::onDraftChange,
            onSend = viewModel::send,
            onCancelEdit = viewModel::cancelEdit,
            onReachedEnd = viewModel::reachedEnd,
            onLoadOlder = viewModel::loadOlder,
            onFillGap = viewModel::fillGap,
            onScrollTargetConsumed = viewModel::consumeScrollTarget,
            onRetryLoad = viewModel::retryLoad,
        ),
        rowCallbacks = BlubberRowCallbacks(
            onEdit = viewModel::beginEdit,
            onDelete = { pendingDeletionId = it.id },
            onRetry = viewModel::retry,
            onDiscard = viewModel::discard,
            onReport = { comment ->
                report(
                    ContentReport.Item(
                        kind = ContentReport.Kind.BLUBBER_COMMENT,
                        itemId = comment.id,
                        containerId = comment.threadId,
                        createdAt = comment.mkdate,
                    ),
                )
            },
            onHideAuthor = { pendingHideId = it.id },
            onOpenImage = { url -> openInBrowser(context, url) },
        ),
        modifier = modifier,
    )

    state.comment(pendingHideId)?.let { comment ->
        StudAppHidePersonDialog(
            name = comment.authorName,
            onConfirm = {
                pendingHideId = null
                viewModel.hideAuthor(comment)
            },
            onDismiss = { pendingHideId = null },
        )
    }
    BlubberChannelOverlays(
        state = state,
        viewModel = viewModel,
        pendingDeletion = state.comment(pendingDeletionId),
        onDeletionHandled = { pendingDeletionId = null },
        showsSearch = showsSearch,
        onSearchClosed = { showsSearch = false },
        showsParticipants = showsParticipants,
        onParticipantsClosed = { showsParticipants = false },
        threadId = thread?.id.orEmpty(),
        onLeft = onBack,
    )
}

private fun BlubberChannelUiState.comment(id: String?): BlubberComment? =
    rows.firstNotNullOfOrNull { row -> (row as? BlubberTimelineRow.Comment)?.comment?.takeIf { it.id == id } }

/**
 * One open channel without a screen model, so previews and snapshots can
 * render every state: the title bar, the timeline or what stands in for it,
 * and the input with the notices above it.
 *
 * @param state What the channel shows.
 * @param thread The channel; null until it has been read from the store.
 * @param draft Text in the input.
 * @param isEditing Whether the input changes an own message instead of writing a new one.
 * @param scrollTarget Key of a message to bring on screen, e.g. from the search.
 * @param backTitle Caption of the way back.
 * @param actions What the channel can trigger.
 * @param rowCallbacks What a single message can trigger.
 * @param modifier Layout modifier.
 */
@Composable
fun BlubberChannelContent(
    state: BlubberChannelUiState,
    thread: BlubberThread?,
    draft: String,
    isEditing: Boolean,
    scrollTarget: String?,
    backTitle: String,
    actions: BlubberChannelActions,
    rowCallbacks: BlubberRowCallbacks,
    modifier: Modifier = Modifier,
) {
    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize().padding(bottom = bottomBarInset()).imePadding()) {
            BlubberChannelHeader(
                title = thread?.name.orEmpty(),
                backTitle = backTitle,
                isFollowed = state.isFollowed,
                isPrivate = thread?.contextType == BlubberContextType.PRIVATE,
                canReport = state.reportTo != null && thread != null,
                actions = actions,
            )
            Box(Modifier.weight(1f)) {
                BlubberChannelBody(state, scrollTarget, actions, rowCallbacks)
            }
            BlubberComposerArea(state, thread, draft, isEditing, actions)
        }
    }
}

/** The timeline, or the state that stands in for it. */
@Composable
private fun BlubberChannelBody(
    state: BlubberChannelUiState,
    scrollTarget: String?,
    actions: BlubberChannelActions,
    rowCallbacks: BlubberRowCallbacks,
) {
    when {
        state.isUnavailable -> StudAppEmptyState(
            icon = Icons.Outlined.Feedback,
            title = stringResource(R.string.blubber_channel_unavailable_title),
            description = stringResource(R.string.blubber_channel_unavailable_desc),
        )
        state.rows.isEmpty() && state.loadFailed -> StudAppErrorState(
            title = stringResource(R.string.blubber_list_error_title),
            message = stringResource(R.string.blubber_list_error_message),
            retryLabel = stringResource(R.string.blubber_retry),
            onRetry = actions.onRetryLoad,
        )
        state.rows.isEmpty() && state.hasLoadedOnce -> StudAppEmptyState(
            icon = Icons.Outlined.Forum,
            title = stringResource(R.string.blubber_channel_empty_title),
            description = stringResource(R.string.blubber_channel_empty_desc),
        )
        else -> BlubberTimelineList(state, scrollTarget, actions, rowCallbacks)
    }
}

/** Input area: the notices that belong above it, and the input itself. */
@Composable
private fun BlubberComposerArea(
    state: BlubberChannelUiState,
    thread: BlubberThread?,
    draft: String,
    isEditing: Boolean,
    actions: BlubberChannelActions,
) {
    if (thread?.isCommentable != true || state.isUnavailable) return
    if (thread.contextType == BlubberContextType.PUBLIC) BlubberPublicNotice()
    if (isEditing) BlubberEditingNotice(onCancel = actions.onCancelEdit)
    BlubberComposer(
        text = draft,
        onTextChange = actions.onDraftChange,
        placeholder = stringResource(R.string.blubber_composer_placeholder),
        sendLabel = stringResource(if (isEditing) R.string.blubber_composer_save else R.string.blubber_composer_send),
        onSend = actions.onSend,
    )
}

/** Everything that appears on top of the channel: dialogs and sheets. */
@Composable
private fun BlubberChannelOverlays(
    state: BlubberChannelUiState,
    viewModel: BlubberChannelViewModel,
    pendingDeletion: BlubberComment?,
    onDeletionHandled: () -> Unit,
    showsSearch: Boolean,
    onSearchClosed: () -> Unit,
    showsParticipants: Boolean,
    onParticipantsClosed: () -> Unit,
    threadId: String,
    onLeft: () -> Unit,
) {
    val searchText by viewModel.searchText.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    if (pendingDeletion != null) {
        BlubberDeleteDialog(
            onConfirm = {
                onDeletionHandled()
                viewModel.delete(pendingDeletion)
            },
            onDismiss = onDeletionHandled,
        )
    }
    if (state.editFailed) {
        BlubberNoticeDialog(
            title = stringResource(R.string.blubber_channel_edit_failed_title),
            message = stringResource(R.string.blubber_channel_edit_failed_message),
            onDismiss = viewModel::acknowledgeEditFailure,
        )
    }
    if (state.sendFailed) {
        BlubberNoticeDialog(
            title = stringResource(R.string.blubber_channel_send_failed_title),
            message = stringResource(R.string.blubber_channel_send_failed_message),
            onDismiss = viewModel::acknowledgeSendFailure,
        )
    }
    if (showsSearch) {
        BlubberChannelSearchSheet(
            searchText = searchText,
            results = searchResults,
            onSearchChange = viewModel::search,
            onSelect = { comment ->
                onSearchClosed()
                viewModel.jumpTo(comment)
            },
            onDismiss = {
                onSearchClosed()
                viewModel.clearSearch()
            },
        )
    }
    if (showsParticipants) {
        BlubberParticipantsSheet(
            threadId = threadId,
            onLeft = {
                onParticipantsClosed()
                onLeft()
            },
            onDismiss = onParticipantsClosed,
        )
    }
}

@Composable
private fun BlubberTimelineList(
    state: BlubberChannelUiState,
    scrollTarget: String?,
    actions: BlubberChannelActions,
    rowCallbacks: BlubberRowCallbacks,
) {
    val listState = rememberLazyListState()
    val rows = state.rows
    val offersOlder = !state.historyExhausted && state.hasLoadedOnce
    BlubberTimelinePositioning(
        listState = listState,
        rows = rows,
        rowsBefore = if (offersOlder) 1 else 0,
        hasLoadedOnce = state.hasLoadedOnce,
        scrollTarget = scrollTarget,
        onScrollTargetConsumed = actions.onScrollTargetConsumed,
        onReachedEnd = actions.onReachedEnd,
    )
    val bubbleContext = BlubberBubbleContext(
        currentUserId = state.currentUserId,
        mediaHost = state.mediaHost,
        canReport = state.reportTo != null,
    )
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = Spacing.l, vertical = Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        if (offersOlder) {
            item(key = "load-older") {
                BlubberGapRow(
                    title = stringResource(R.string.blubber_channel_load_older),
                    onClick = actions.onLoadOlder,
                    isLoading = state.isLoadingOlder,
                )
            }
        }
        items(rows, key = { it.key }) { row ->
            BlubberTimelineRowView(
                row = row,
                context = bubbleContext,
                isLoadingOlder = state.isLoadingOlder,
                onFillGap = actions.onFillGap,
                callbacks = rowCallbacks,
            )
        }
    }
}

/**
 * Where the channel sits while messages come and go.
 *
 * It opens where the reader stopped - at the first unseen message, or at the
 * end when there is none - and stays there afterwards. A later message only
 * follows the reader when they are already at the end; otherwise reading
 * further up would be yanked away with every poll.
 *
 * @param rowsBefore List items above the first of [rows], such as the one that loads older messages.
 */
@Composable
private fun BlubberTimelinePositioning(
    listState: LazyListState,
    rows: List<BlubberTimelineRow>,
    rowsBefore: Int,
    hasLoadedOnce: Boolean,
    scrollTarget: String?,
    onScrollTargetConsumed: () -> Unit,
    onReachedEnd: () -> Unit,
) {
    var positioned by rememberSaveable { mutableStateOf(false) }
    BlubberOpenPosition(
        listState = listState,
        rows = rows,
        rowsBefore = rowsBefore,
        ready = hasLoadedOnce && !positioned,
        onPositioned = { positioned = true },
        onReachedEnd = onReachedEnd,
    )
    BlubberFollowNewMessages(listState, rows, rowsBefore, positioned, onReachedEnd)
    BlubberJumpToTarget(listState, rows, rowsBefore, scrollTarget, onScrollTargetConsumed)
}

/** Opens the channel at the first unseen message, or at its end. */
@Composable
private fun BlubberOpenPosition(
    listState: LazyListState,
    rows: List<BlubberTimelineRow>,
    rowsBefore: Int,
    ready: Boolean,
    onPositioned: () -> Unit,
    onReachedEnd: () -> Unit,
) {
    LaunchedEffect(ready, rows.isEmpty()) {
        if (!ready || rows.isEmpty()) return@LaunchedEffect
        onPositioned()
        val unreadIndex = rows.indexOfFirst { it is BlubberTimelineRow.UnreadDivider }
        listState.scrollToItem(rowsBefore + if (unreadIndex >= 0) unreadIndex else rows.lastIndex)
        if (unreadIndex < 0) onReachedEnd()
    }
}

/** Lets a new message pull the view along, but only from the end. */
@Composable
private fun BlubberFollowNewMessages(
    listState: LazyListState,
    rows: List<BlubberTimelineRow>,
    rowsBefore: Int,
    positioned: Boolean,
    onReachedEnd: () -> Unit,
) {
    val lastKey = rows.lastOrNull()?.key
    LaunchedEffect(lastKey) {
        if (!positioned || lastKey == null) return@LaunchedEffect
        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: return@LaunchedEffect
        if (lastVisible < rowsBefore + rows.lastIndex - 1) return@LaunchedEffect
        listState.animateScrollToItem(rowsBefore + rows.lastIndex)
        onReachedEnd()
    }
}

/** Brings a message chosen from the search on screen. */
@Composable
private fun BlubberJumpToTarget(
    listState: LazyListState,
    rows: List<BlubberTimelineRow>,
    rowsBefore: Int,
    scrollTarget: String?,
    onScrollTargetConsumed: () -> Unit,
) {
    LaunchedEffect(scrollTarget) {
        val target = scrollTarget ?: return@LaunchedEffect
        val index = rows.indexOfFirst { it.key == target }
        if (index >= 0) listState.animateScrollToItem(rowsBefore + index)
        onScrollTargetConsumed()
    }
}

@Composable
private fun BlubberTimelineRowView(
    row: BlubberTimelineRow,
    context: BlubberBubbleContext,
    isLoadingOlder: Boolean,
    onFillGap: (BlubberRange) -> Unit,
    callbacks: BlubberRowCallbacks,
) {
    when (row) {
        is BlubberTimelineRow.Gap -> BlubberGapRow(
            title = stringResource(R.string.blubber_channel_load_older),
            onClick = { onFillGap(row.range) },
            periodText = periodText(row.range),
            isLoading = isLoadingOlder,
        )
        is BlubberTimelineRow.UnreadDivider -> BlubberUnreadDivider(unreadDividerLabel(row.count))
        is BlubberTimelineRow.Comment -> BlubberCommentBubble(row.comment, context, callbacks)
        is BlubberTimelineRow.Outbox -> BlubberOutboxBubble(row.item, callbacks)
    }
}

/**
 * Shown above the input in a public channel: what is written here is
 * readable by everyone at the institution, not just by whoever the title
 * names.
 */
@Composable
private fun BlubberPublicNotice() {
    val colors = studAppColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.backgroundSecondary)
            .padding(horizontal = Spacing.l, vertical = Spacing.xs)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.Language,
            contentDescription = null,
            tint = colors.onBackground,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(Spacing.s))
        Text(
            text = stringResource(R.string.blubber_channel_public_notice),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onBackground,
        )
    }
}

/** Shown above the input while an own message is being changed. */
@Composable
private fun BlubberEditingNotice(onCancel: () -> Unit) {
    val colors = studAppColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.accentSoft)
            .padding(start = Spacing.l, end = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Edit,
            contentDescription = null,
            tint = colors.onBackground,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(Spacing.s))
        Text(
            text = stringResource(R.string.blubber_channel_editing),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.onBackground,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onCancel) {
            Text(
                text = stringResource(R.string.blubber_channel_editing_cancel),
                style = MaterialTheme.typography.labelMedium,
                color = colors.accentOnSoft,
            )
        }
    }
}

@Composable
private fun BlubberDeleteDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.blubber_channel_delete_title)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.blubber_channel_delete_confirm), color = studAppColors().dangerOnSurface)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.blubber_channel_editing_cancel)) }
        },
    )
}

/** A notice the user only acknowledges. */
@Composable
private fun BlubberNoticeDialog(title: String, message: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.blubber_ok)) }
        },
    )
}

/** Hands a picture's address to the browser, where opening it is the reader's own decision. */
private fun openInBrowser(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** The activity hosting [this] context, if any. */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
