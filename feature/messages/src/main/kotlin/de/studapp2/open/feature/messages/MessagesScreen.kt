// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.messages

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.Message
import de.studapp2.open.ui.components.LoadingView
import de.studapp2.open.ui.components.StudAppBulkProgressOverlay
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppErrorState
import de.studapp2.open.ui.components.StudAppHeaderActionMenu
import de.studapp2.open.ui.components.StudAppHelpSheet
import de.studapp2.open.ui.components.StudAppMainNavBar
import de.studapp2.open.ui.components.StudAppMenuItem
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppPrimaryButton
import de.studapp2.open.ui.components.StudAppRelativeTimestamp
import de.studapp2.open.ui.components.StudAppSearchField
import de.studapp2.open.ui.components.StudAppSegmented
import de.studapp2.open.ui.components.WidgetCard
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.components.bottomBarPadding
import de.studapp2.open.ui.components.rememberSelectedIds
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

@Composable
fun MessagesScreen(
    viewModel: MessagesViewModel,
    onMessageClick: (Message) -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettings: (() -> Unit)? = null,
    onCompose: (() -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val unread by viewModel.unreadCount.collectAsStateWithLifecycle()
    val bulkProgress by viewModel.bulkProgress.collectAsStateWithLifecycle()
    MessagesContent(
        state = state,
        unread = unread,
        bulkProgress = bulkProgress,
        actions = MessagesActions(
            onMessageClick = onMessageClick,
            onRefresh = viewModel::refresh,
            onMarkAllRead = viewModel::markAllRead,
            onMarkSelectedRead = viewModel::markSelectedRead,
            onFilterSelect = viewModel::setFilter,
            onLoadOlder = viewModel::loadOlder,
            onCompose = onCompose,
            onOpenSettings = onOpenSettings,
        ),
        modifier = modifier,
    )
}

/** Callbacks for [MessagesContent], grouped to keep its parameter list small. */
data class MessagesActions(
    val onMessageClick: (Message) -> Unit,
    val onRefresh: () -> Unit,
    val onMarkAllRead: () -> Unit,
    val onMarkSelectedRead: (List<String>) -> Unit,
    val onFilterSelect: (MessageFilter) -> Unit,
    val onLoadOlder: () -> Unit = {},
    val onCompose: (() -> Unit)? = null,
    val onOpenSettings: (() -> Unit)? = null,
)

/** Stateless messages tab: header chrome, filtered list, compose button and bulk progress. */
@Composable
fun MessagesContent(
    state: MessagesUiState,
    unread: Int,
    bulkProgress: BulkProgress?,
    actions: MessagesActions,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    val selected = rememberSelectedIds()
    // When the org doesn't offer messaging, hide every interactive affordance
    // (compose, filter, search, select) and just show the unavailable hint.
    val unsupported = state is MessagesUiState.Unsupported
    // Compose stays available only outside selection mode and for supported orgs.
    val composeAction = actions.onCompose?.takeIf { !selectionMode && !unsupported }

    StudAppPageBackground(modifier = modifier) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                MessagesHeader(
                    actions = actions,
                    state = state,
                    chrome = MessagesHeaderState(
                        unread = unread,
                        unsupported = unsupported,
                        selectionMode = selectionMode,
                        selected = selected,
                        onSelectionModeChange = { selectionMode = it },
                        onComposeMenu = actions.onCompose,
                        onOpenSettings = actions.onOpenSettings,
                    ),
                    query = query,
                    onQueryChange = { query = it },
                )
                MessagesRefreshSection(
                    state = state,
                    query = query,
                    selectionMode = selectionMode,
                    selected = selected,
                    onRefresh = actions.onRefresh,
                    onMessageClick = actions.onMessageClick,
                    onLoadOlder = actions.onLoadOlder,
                )
            }
            if (composeAction != null) {
                ComposeFab(
                    onCompose = composeAction,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = bottomBarInset()),
                )
            }
            // Bulk mark-as-read overlay – only for large batches, matching iOS.
            bulkProgress?.takeIf { it.total >= BULK_PROGRESS_THRESHOLD }?.let { progress ->
                StudAppBulkProgressOverlay(
                    title = pluralStringResource(
                        R.plurals.messages_bulk_progress,
                        progress.total,
                        progress.done,
                        progress.total,
                    ),
                    progress = if (progress.total > 0) progress.done.toFloat() / progress.total else 0f,
                )
            }
        }
    }
}

/**
 * Bundles the header's chrome inputs: live counters, the org-capability flag
 * and the selection-mode plumbing. Keeps [MessagesHeader]'s parameter list lean.
 */
private class MessagesHeaderState(
    val unread: Int,
    val unsupported: Boolean,
    val selectionMode: Boolean,
    val selected: SnapshotStateList<String>,
    val onSelectionModeChange: (Boolean) -> Unit,
    val onComposeMenu: (() -> Unit)?,
    val onOpenSettings: (() -> Unit)?,
) {
    /** Filter and search only show for a supported org outside selection mode. */
    val showBrowseChrome: Boolean get() = !selectionMode && !unsupported

    fun enterSelection() {
        selected.clear()
        onSelectionModeChange(true)
    }

    fun exitSelection() {
        onSelectionModeChange(false)
        selected.clear()
    }
}

/**
 * Top chrome of the messages screen: nav bar with overflow menu, plus the
 * filter bar and search field (or the selection action row in selection mode).
 * Keeps all affordance-visibility branching out of [MessagesScreen].
 */
@Composable
private fun MessagesHeader(
    actions: MessagesActions,
    state: MessagesUiState,
    chrome: MessagesHeaderState,
    query: String,
    onQueryChange: (String) -> Unit,
) {
    var showHelp by rememberSaveable { mutableStateOf(false) }
    if (showHelp) {
        StudAppHelpSheet(
            title = stringResource(R.string.messages_help_title),
            body = stringResource(R.string.messages_help_body),
            icon = Icons.Default.Email,
            onDismiss = { showHelp = false },
        )
    }
    StudAppMainNavBar(
        title = stringResource(R.string.messages_title),
        trailing = {
            MessagesOverflowMenu(
                unread = chrome.unread,
                markAllLabel = stringResource(R.string.messages_mark_all_read),
                onCompose = chrome.onComposeMenu.takeUnless { chrome.unsupported },
                onMarkAllRead = actions.onMarkAllRead,
                onSelect = chrome::enterSelection,
                onHelp = { showHelp = true },
                onOpenSettings = chrome.onOpenSettings,
                showSelect = !chrome.unsupported,
                showMarkAll = !chrome.unsupported,
            )
        },
    )
    if (chrome.showBrowseChrome) {
        MessagesFilterBar(
            filter = (state as? MessagesUiState.Loaded)?.filter ?: MessageFilter.Unread,
            unread = chrome.unread,
            onSelect = actions.onFilterSelect,
        )
    }
    if (chrome.selectionMode) {
        BackHandler(onBack = chrome::exitSelection)
        SelectionActionRow(
            canMark = chrome.selected.isNotEmpty(),
            onMark = {
                actions.onMarkSelectedRead(chrome.selected.toList())
                chrome.exitSelection()
            },
            onDone = chrome::exitSelection,
        )
    }
    if (chrome.showBrowseChrome) {
        StudAppSearchField(
            text = query,
            onTextChange = onQueryChange,
            placeholder = stringResource(R.string.messages_search_hint),
            clearContentDescription = stringResource(R.string.messages_search_clear),
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.s),
        )
    }
}

/** Pull-to-refresh wrapper around the messages list content. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessagesRefreshSection(
    state: MessagesUiState,
    query: String,
    selectionMode: Boolean,
    selected: SnapshotStateList<String>,
    onRefresh: () -> Unit,
    onMessageClick: (Message) -> Unit,
    onLoadOlder: () -> Unit,
) {
    PullToRefreshBox(
        isRefreshing = state is MessagesUiState.Loading,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        MessagesStateContent(
            state = state,
            query = query,
            selectionMode = selectionMode,
            selected = selected,
            onRetry = onRefresh,
            onMessageClick = onMessageClick,
            onLoadOlder = onLoadOlder,
        )
    }
}

/** Floating action button that opens the new-message composer. */
@Composable
private fun ComposeFab(onCompose: () -> Unit, modifier: Modifier = Modifier) {
    FloatingActionButton(
        onClick = onCompose,
        containerColor = studAppColors().accent,
        contentColor = Color.White,
        // Full circle, matching the iOS compose button (not the M3 rounded-square).
        shape = CircleShape,
        modifier = modifier.padding(Spacing.l),
    ) {
        Icon(
            Icons.AutoMirrored.Filled.Message,
            contentDescription = stringResource(R.string.messages_compose),
        )
    }
}

/** Overflow action menu: Compose · Mark all read · Select · Help · Settings. */
@Composable
private fun MessagesOverflowMenu(
    unread: Int,
    markAllLabel: String,
    onCompose: (() -> Unit)?,
    onMarkAllRead: () -> Unit,
    onSelect: () -> Unit,
    onHelp: () -> Unit,
    onOpenSettings: (() -> Unit)?,
    showSelect: Boolean = true,
    showMarkAll: Boolean = true,
) {
    StudAppHeaderActionMenu(
        contentDescription = stringResource(R.string.messages_menu),
    ) { dismiss ->
        if (onCompose != null) {
            StudAppMenuItem(
                icon = Icons.AutoMirrored.Filled.Message,
                text = stringResource(R.string.messages_compose),
                onClick = {
                    dismiss()
                    onCompose()
                },
            )
        }
        if (unread > 0 && showMarkAll) {
            StudAppMenuItem(
                icon = Icons.Default.DoneAll,
                text = markAllLabel,
                onClick = {
                    dismiss()
                    onMarkAllRead()
                },
            )
        }
        if (showSelect) {
            StudAppMenuItem(
                icon = Icons.Default.CheckCircle,
                text = stringResource(R.string.messages_select),
                onClick = {
                    dismiss()
                    onSelect()
                },
            )
        }
        // Contextual help + settings footer, mirroring the iOS grouped menu.
        HorizontalDivider()
        StudAppMenuItem(
            icon = Icons.Default.HelpOutline,
            text = stringResource(R.string.messages_help),
            onClick = {
                dismiss()
                onHelp()
            },
        )
        if (onOpenSettings != null) {
            StudAppMenuItem(
                icon = Icons.Default.Settings,
                text = stringResource(R.string.messages_settings),
                onClick = {
                    dismiss()
                    onOpenSettings()
                },
            )
        }
    }
}

/**
 * Three-segment filter above the list: Eingang / Ausgang / Ungelesen. Mirrors
 * the iOS segmented picker – the "Ungelesen" segment carries a small brand-
 * coloured dot when there is at least one unread message. The dot answers
 * "is there anything here at all?" without a numeric badge; the list itself
 * shows the exact figure.
 */
@Composable
private fun MessagesFilterBar(
    filter: MessageFilter,
    unread: Int,
    onSelect: (MessageFilter) -> Unit,
) {
    val inboxLabel = stringResource(R.string.messages_filter_inbox)
    val sentLabel = stringResource(R.string.messages_filter_sent)
    val unreadLabel = stringResource(R.string.messages_filter_unread)
    StudAppSegmented(
        selection = filter,
        options = listOf(MessageFilter.Inbox, MessageFilter.Sent, MessageFilter.Unread),
        onSelect = onSelect,
        // The unread segment gets a trailing dot glyph when something is unread –
        // independent of colour, so the cue is not colour-only.
        label = {
            when (it) {
                MessageFilter.Inbox -> inboxLabel
                MessageFilter.Sent -> sentLabel
                MessageFilter.Unread -> if (unread > 0) "$unreadLabel •" else unreadLabel
            }
        },
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.s),
    )
}

/** Action row shown in selection mode: mark selected read / done. */
@Composable
private fun SelectionActionRow(canMark: Boolean, onMark: () -> Unit, onDone: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onMark, enabled = canMark) {
            Text(stringResource(R.string.messages_mark_all_read))
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onDone) {
            Text(stringResource(R.string.messages_select_done))
        }
    }
}

/** Loading / error / loaded-list dispatch for the messages screen. */
@Composable
private fun MessagesStateContent(
    state: MessagesUiState,
    query: String,
    selectionMode: Boolean,
    selected: SnapshotStateList<String>,
    onRetry: () -> Unit,
    onMessageClick: (Message) -> Unit,
    onLoadOlder: () -> Unit,
) {
    when (val s = state) {
        is MessagesUiState.Loading -> LoadingView()
        is MessagesUiState.Unsupported -> StudAppEmptyState(
            icon = Icons.Filled.Block,
            title = stringResource(R.string.messages_unsupported_title),
            description = stringResource(R.string.messages_unsupported_desc),
        )
        is MessagesUiState.Error -> StudAppErrorState(
            title = stringResource(R.string.messages_error_title),
            message = stringResource(R.string.messages_error_message),
            retryLabel = stringResource(R.string.messages_retry),
            onRetry = onRetry,
        )
        is MessagesUiState.Loaded -> {
            val q = query.trim()
            val shown = if (q.isEmpty()) {
                s.messages
            } else {
                s.messages.filter {
                    it.subject.contains(q, ignoreCase = true) ||
                        (it.senderName?.contains(q, ignoreCase = true) == true)
                }
            }
            if (shown.isEmpty()) {
                StudAppEmptyState(
                    icon = Icons.AutoMirrored.Filled.Message,
                    title = stringResource(R.string.messages_empty_title),
                    description = stringResource(R.string.messages_empty_desc),
                )
            } else {
                MessageList(
                    shown = shown,
                    searching = q.isNotEmpty(),
                    selectionMode = selectionMode,
                    selected = selected,
                    onMessageClick = onMessageClick,
                    onLoadOlder = onLoadOlder.takeIf { s.hasOlder },
                )
            }
        }
    }
}

/** Soft cap: how many rows show before the "Load more" row reveals the rest. */
private const val SOFT_ROW_LIMIT = 5

/**
 * Loaded message list with a soft cap (mirrors iOS): when not searching, only
 * the newest [SOFT_ROW_LIMIT] rows show until the user taps "Load more". A
 * search shows all matches so nothing is hidden behind the cap. Once everything
 * loaded is visible, [onLoadOlder] (when set) reads older messages from the cache.
 */
@Composable
private fun MessageList(
    shown: List<Message>,
    searching: Boolean,
    selectionMode: Boolean,
    selected: SnapshotStateList<String>,
    onMessageClick: (Message) -> Unit,
    onLoadOlder: (() -> Unit)?,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val capped = !searching && !expanded && shown.size > SOFT_ROW_LIMIT
    val visible = if (capped) shown.take(SOFT_ROW_LIMIT) else shown
    LazyColumn(Modifier.fillMaxSize(), contentPadding = bottomBarPadding()) {
        items(visible, key = { it.id }) { msg ->
            MessageRow(
                msg = msg,
                selectionMode = selectionMode,
                isSelected = msg.id in selected,
                onClick = {
                    if (selectionMode) {
                        if (msg.id in selected) selected.remove(msg.id) else selected.add(msg.id)
                    } else {
                        onMessageClick(msg)
                    }
                },
            )
        }
        if (capped) {
            item(key = "load-more") {
                LoadMoreRow(hidden = shown.size - SOFT_ROW_LIMIT, onClick = { expanded = true })
            }
        } else if (onLoadOlder != null) {
            item(key = "load-older") {
                StudAppPrimaryButton(
                    text = stringResource(R.string.messages_load_older),
                    onClick = onLoadOlder,
                    leadingIcon = Icons.Default.MoreHoriz,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.l, vertical = Spacing.s),
                )
            }
        }
    }
}

/** Filled brand button that reveals the messages hidden behind the soft cap.
 *  Mirrors the iOS Messages "load more" affordance (solid brand fill, white
 *  label) rather than a subtle text link. */
@Composable
private fun LoadMoreRow(hidden: Int, onClick: () -> Unit) {
    StudAppPrimaryButton(
        text = pluralStringResource(R.plurals.messages_load_more, hidden, hidden),
        onClick = onClick,
        leadingIcon = Icons.Default.MoreHoriz,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.l, vertical = Spacing.s),
    )
}

@Composable
private fun MessageRow(
    msg: Message,
    onClick: () -> Unit,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
) {
    val colors = studAppColors()
    val openLabel = stringResource(UiR.string.ui_a11y_open_message)
    WidgetCard(
        cornerRadius = Radius.listRow,
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.l, vertical = Spacing.xs)
            .clickable(
                onClickLabel = if (selectionMode) null else openLabel,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selectionMode) {
                Icon(
                    if (isSelected) {
                        Icons.Default.CheckCircle
                    } else {
                        Icons.Default.RadioButtonUnchecked
                    },
                    contentDescription = null,
                    tint = if (isSelected) colors.accent else colors.onSurfaceVariant,
                )
                Spacer(Modifier.size(Spacing.s))
            }
            if (!msg.isRead) {
                val unreadLabel = stringResource(R.string.message_unread)
                // Status is conveyed by the dot AND the bold subject (not colour
                // alone); the dot also carries a text label for screen readers.
                Box(
                    Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(colors.accent)
                        .semantics { contentDescription = unreadLabel },
                )
                Spacer(Modifier.size(Spacing.s))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = msg.subject.ifBlank { stringResource(R.string.message_unknown_sender) },
                    // Mirrors the iOS subject row: 17pt body with a weight-only
                    // read signal (semibold unread / regular read), full-contrast
                    // colour either way.
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (msg.isRead) FontWeight.Normal else FontWeight.Medium,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                msg.senderName?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.size(Spacing.s))
            StudAppRelativeTimestamp(epochSeconds = msg.mkdate)
        }
    }
}
