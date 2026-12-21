// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Public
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.ContentReport
import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberContextType
import de.studapp2.open.core.domain.blubber.BlubberRange
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.core.domain.blubber.BlubberTimelineRow
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppHidePersonDialog
import de.studapp2.open.ui.components.blubber.BlubberComposer
import de.studapp2.open.ui.components.blubber.BlubberGapRow
import de.studapp2.open.ui.components.blubber.BlubberUnreadDivider
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.components.launchContentReport
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * One open channel, wired to its screen model.
 *
 * @param viewModel Supplies the messages and keeps them current.
 * @param onBack Leaves the channel.
 * @param modifier Layout modifier.
 */
@Composable
fun BlubberChannelScreen(
    viewModel: BlubberChannelViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val thread by viewModel.thread.collectAsStateWithLifecycle()
    val scrollTarget by viewModel.scrollTarget.collectAsStateWithLifecycle()
    var pendingDeletion by remember { mutableStateOf<BlubberComment?>(null) }
    var pendingHide by remember { mutableStateOf<BlubberComment?>(null) }
    var showsSearch by rememberSaveable { mutableStateOf(false) }
    var showsParticipants by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current

    // Rotation disposes this effect too; closing then would mark the channel
    // read, trim it and restart everything. Only a real leave closes it, and
    // open() on an already open channel does nothing.
    DisposableEffect(viewModel) {
        viewModel.open()
        onDispose { if (context.findActivity()?.isChangingConfigurations != true) viewModel.close() }
    }
    BackHandler(onBack = onBack)

    Column(modifier.fillMaxSize().padding(bottom = bottomBarInset())) {
        BlubberChannelHeader(
            title = thread?.displayName().orEmpty(),
            isFollowed = state.isFollowed,
            isPrivate = thread?.contextType == BlubberContextType.PRIVATE,
            onBack = onBack,
            onToggleFollow = viewModel::toggleFollow,
            onSearch = { showsSearch = true },
            onParticipants = { showsParticipants = true },
        )
        Box(Modifier.weight(1f)) {
            BlubberChannelBody(
                state = state,
                scrollTarget = scrollTarget,
                viewModel = viewModel,
                rowCallbacks = BlubberRowCallbacks(
                    onEdit = viewModel::beginEdit,
                    onDelete = { pendingDeletion = it },
                    onRetry = viewModel::retry,
                    onDiscard = viewModel::discard,
                    onReport = { comment ->
                        launchContentReport(
                            context = context,
                            address = state.reportAddress,
                            item = ContentReport.Item(
                                kind = ContentReport.Kind.BLUBBER_COMMENT,
                                itemId = comment.id,
                                containerId = comment.threadId,
                                createdAt = comment.mkdate,
                            ),
                        )
                    },
                    onHideAuthor = { pendingHide = it },
                ),
            )
        }
        BlubberComposerArea(state = state, thread = thread, viewModel = viewModel)
    }

    pendingHide?.let { comment ->
        StudAppHidePersonDialog(
            name = comment.authorName,
            onConfirm = {
                pendingHide = null
                viewModel.hideAuthor(comment)
            },
            onDismiss = { pendingHide = null },
        )
    }
    BlubberChannelOverlays(
        state = state,
        viewModel = viewModel,
        pendingDeletion = pendingDeletion,
        onDeletionHandled = { pendingDeletion = null },
        showsSearch = showsSearch,
        onSearchClosed = { showsSearch = false },
        showsParticipants = showsParticipants,
        onParticipantsClosed = { showsParticipants = false },
        threadId = thread?.id.orEmpty(),
        onLeft = onBack,
    )
}

/** The timeline, or the state that stands in for it. */
@Composable
private fun BlubberChannelBody(
    state: BlubberChannelUiState,
    scrollTarget: String?,
    viewModel: BlubberChannelViewModel,
    rowCallbacks: BlubberRowCallbacks,
) {
    when {
        state.isUnavailable -> StudAppEmptyState(
            icon = Icons.Filled.Forum,
            title = stringResource(R.string.blubber_channel_unavailable_title),
            description = stringResource(R.string.blubber_channel_unavailable_desc),
        )
        state.rows.isEmpty() && state.hasLoadedOnce -> StudAppEmptyState(
            icon = Icons.Filled.Forum,
            title = stringResource(R.string.blubber_channel_empty_title),
            description = stringResource(R.string.blubber_channel_empty_desc),
        )
        else -> BlubberTimelineList(
            state = state,
            scrollTarget = scrollTarget,
            onScrollTargetConsumed = viewModel::consumeScrollTarget,
            onReachedEnd = viewModel::reachedEnd,
            onLoadOlder = viewModel::loadOlder,
            onFillGap = viewModel::fillGap,
            rowCallbacks = rowCallbacks,
        )
    }
}

/** Input area: the notices that belong above it, and the input itself. */
@Composable
private fun BlubberComposerArea(
    state: BlubberChannelUiState,
    thread: BlubberThread?,
    viewModel: BlubberChannelViewModel,
) {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val editing by viewModel.editingComment.collectAsStateWithLifecycle()
    if (thread?.isCommentable != true || state.isUnavailable) return
    if (thread.contextType == BlubberContextType.PUBLIC) BlubberPublicNotice()
    if (editing != null) BlubberEditingNotice(onCancel = viewModel::cancelEdit)
    BlubberComposer(
        text = draft,
        onTextChange = viewModel::onDraftChange,
        placeholder = stringResource(R.string.blubber_composer_placeholder),
        sendLabel = stringResource(
            if (editing == null) R.string.blubber_composer_send else R.string.blubber_composer_save,
        ),
        onSend = viewModel::send,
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
    if (state.editFailed) BlubberEditFailedDialog(onDismiss = viewModel::acknowledgeEditFailure)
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
    onScrollTargetConsumed: () -> Unit,
    onReachedEnd: () -> Unit,
    onLoadOlder: () -> Unit,
    onFillGap: (BlubberRange) -> Unit,
    rowCallbacks: BlubberRowCallbacks,
) {
    val listState = rememberLazyListState()
    val rows = state.rows
    BlubberTimelinePositioning(
        listState = listState,
        rows = rows,
        hasLoadedOnce = state.hasLoadedOnce,
        scrollTarget = scrollTarget,
        onScrollTargetConsumed = onScrollTargetConsumed,
        onReachedEnd = onReachedEnd,
    )
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        if (!state.historyExhausted && state.hasLoadedOnce) {
            item(key = "load-older") {
                BlubberGapRow(
                    title = stringResource(R.string.blubber_channel_load_older),
                    onClick = onLoadOlder,
                    isLoading = state.isLoadingOlder,
                )
            }
        }
        items(rows, key = { it.key }) { row ->
            BlubberTimelineRowView(
                row = row,
                context = BlubberBubbleContext(
                    currentUserId = state.currentUserId,
                    mediaHost = state.mediaHost,
                    canReport = state.reportAddress != null,
                ),
                isLoadingOlder = state.isLoadingOlder,
                onFillGap = onFillGap,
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
 */
@Composable
private fun BlubberTimelinePositioning(
    listState: LazyListState,
    rows: List<BlubberTimelineRow>,
    hasLoadedOnce: Boolean,
    scrollTarget: String?,
    onScrollTargetConsumed: () -> Unit,
    onReachedEnd: () -> Unit,
) {
    var positioned by rememberSaveable { mutableStateOf(false) }
    BlubberOpenPosition(
        listState = listState,
        rows = rows,
        ready = hasLoadedOnce && !positioned,
        onPositioned = { positioned = true },
        onReachedEnd = onReachedEnd,
    )
    BlubberFollowNewMessages(listState, rows, positioned, onReachedEnd)
    BlubberJumpToTarget(listState, rows, scrollTarget, onScrollTargetConsumed)
}

/** Opens the channel at the first unseen message, or at its end. */
@Composable
private fun BlubberOpenPosition(
    listState: LazyListState,
    rows: List<BlubberTimelineRow>,
    ready: Boolean,
    onPositioned: () -> Unit,
    onReachedEnd: () -> Unit,
) {
    LaunchedEffect(ready, rows.isEmpty()) {
        if (!ready || rows.isEmpty()) return@LaunchedEffect
        onPositioned()
        val unreadIndex = rows.indexOfFirst { it is BlubberTimelineRow.UnreadDivider }
        listState.scrollToItem(if (unreadIndex >= 0) unreadIndex else rows.lastIndex)
        if (unreadIndex < 0) onReachedEnd()
    }
}

/** Lets a new message pull the view along, but only from the end. */
@Composable
private fun BlubberFollowNewMessages(
    listState: LazyListState,
    rows: List<BlubberTimelineRow>,
    positioned: Boolean,
    onReachedEnd: () -> Unit,
) {
    val lastKey = rows.lastOrNull()?.key
    LaunchedEffect(lastKey) {
        if (!positioned || lastKey == null) return@LaunchedEffect
        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: return@LaunchedEffect
        if (lastVisible < rows.lastIndex - 1) return@LaunchedEffect
        listState.animateScrollToItem(rows.lastIndex)
        onReachedEnd()
    }
}

/** Brings a message chosen from the search on screen. */
@Composable
private fun BlubberJumpToTarget(
    listState: LazyListState,
    rows: List<BlubberTimelineRow>,
    scrollTarget: String?,
    onScrollTargetConsumed: () -> Unit,
) {
    LaunchedEffect(scrollTarget) {
        val target = scrollTarget ?: return@LaunchedEffect
        val index = rows.indexOfFirst { it.key == target }
        if (index >= 0) listState.animateScrollToItem(index)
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

@Composable
private fun BlubberPublicNotice() {
    val colors = studAppColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.backgroundSecondary)
            .padding(horizontal = Spacing.l, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.Public,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(Spacing.s))
        Text(
            text = stringResource(R.string.blubber_channel_public_notice),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
        )
    }
}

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
        Text(
            text = stringResource(R.string.blubber_channel_editing),
            style = MaterialTheme.typography.labelMedium,
            color = colors.accentOnSoft,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onCancel) { Text(stringResource(R.string.blubber_channel_editing_cancel)) }
    }
}

@Composable
private fun BlubberDeleteDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.blubber_channel_delete_title)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.blubber_channel_delete_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.blubber_channel_editing_cancel)) }
        },
    )
}

@Composable
private fun BlubberEditFailedDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.blubber_channel_edit_failed_title)) },
        text = { Text(stringResource(R.string.blubber_channel_edit_failed_message)) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.blubber_channel_editing_cancel)) }
        },
    )
}

/** The activity hosting [this] context, if any. */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
