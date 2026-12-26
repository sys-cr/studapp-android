// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.messages

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.MarkChatRead
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Unsubscribe
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.Message
import de.studapp2.open.ui.components.StudAppBulkProgressOverlay
import de.studapp2.open.ui.components.StudAppEditModeBar
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppErrorState
import de.studapp2.open.ui.components.StudAppHeaderActionMenu
import de.studapp2.open.ui.components.StudAppHelpSheet
import de.studapp2.open.ui.components.StudAppLoadingIndicator
import de.studapp2.open.ui.components.StudAppMainNavBar
import de.studapp2.open.ui.components.StudAppMenuItem
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppSearchField
import de.studapp2.open.ui.components.StudAppSegmented
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.components.rememberSelectedIds
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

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
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    MessagesContent(
        state = state,
        refreshing = refreshing,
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

/**
 * Stateless messages tab, laid out like the iOS inbox: nav bar with the tab's
 * action menu (compose lives there, there is no floating button), the segmented
 * filter on a faint brand strip, the search field, the card list, and in
 * selection mode the edit bar at the bottom.
 */
@Composable
fun MessagesContent(
    state: MessagesUiState,
    unread: Int,
    bulkProgress: BulkProgress?,
    actions: MessagesActions,
    modifier: Modifier = Modifier,
    refreshing: Boolean = false,
    initialSelectionMode: Boolean = false,
    initialQuery: String = "",
) {
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var selectionMode by rememberSaveable { mutableStateOf(initialSelectionMode) }
    val selected = rememberSelectedIds()
    val chrome = MessagesChrome(
        unread = unread,
        unsupported = state is MessagesUiState.Unsupported,
        selectionMode = selectionMode,
        selected = selected,
        onSelectionModeChange = { selectionMode = it },
    )

    // Only for large batches, matching iOS.
    val shownProgress = bulkProgress?.takeIf { it.total >= BULK_PROGRESS_THRESHOLD }

    StudAppPageBackground(modifier = modifier) {
        Box(Modifier.fillMaxSize()) {
            // Under the overlay the page is out of reach for touch and screen readers alike.
            val covered = if (shownProgress != null) Modifier.clearAndSetSemantics {} else Modifier
            Column(covered.fillMaxSize()) {
                MessagesHeader(actions = actions, state = state, chrome = chrome)
                MessagesSearch(state = state, query = query, onQueryChange = { query = it })
                MessagesRefreshSection(
                    state = state,
                    refreshing = refreshing,
                    query = query,
                    chrome = chrome,
                    actions = actions,
                    modifier = Modifier.weight(1f),
                )
                if (selectionMode) {
                    BackHandler(onBack = chrome::exitSelection)
                    MessagesEditBar(chrome = chrome, actions = actions)
                }
            }
            shownProgress?.let { progress ->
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
 * The header's chrome inputs: the unread counter, the org-capability flag and
 * the selection-mode plumbing. Keeps the composables' parameter lists lean.
 */
private class MessagesChrome(
    val unread: Int,
    val unsupported: Boolean,
    override val selectionMode: Boolean,
    val selected: SnapshotStateList<String>,
    val onSelectionModeChange: (Boolean) -> Unit,
) : MessageSelection {
    override fun isSelected(id: String): Boolean = id in selected

    fun enterSelection() {
        selected.clear()
        onSelectionModeChange(true)
    }

    fun exitSelection() {
        onSelectionModeChange(false)
        selected.clear()
    }

    fun toggle(id: String) {
        if (id in selected) selected.remove(id) else selected.add(id)
    }
}

/** Nav bar with the tab's action menu, then the filter (iOS shows it while loading and loaded). */
@Composable
private fun MessagesHeader(actions: MessagesActions, state: MessagesUiState, chrome: MessagesChrome) {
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
            MessagesActionMenu(
                actions = actions.takeUnless { chrome.unsupported },
                onSelect = chrome::enterSelection,
                onHelp = { showHelp = true },
                onOpenSettings = actions.onOpenSettings,
            )
        },
    )
    if (state is MessagesUiState.Loaded || state is MessagesUiState.Loading) {
        MessagesFilterBar(
            filter = (state as? MessagesUiState.Loaded)?.filter ?: MessageFilter.Unread,
            unread = chrome.unread,
            onSelect = actions.onFilterSelect,
        )
    }
}

/** The search field; iOS attaches it to the list, so it shows only while there are messages. */
@Composable
private fun MessagesSearch(state: MessagesUiState, query: String, onQueryChange: (String) -> Unit) {
    if (state !is MessagesUiState.Loaded || state.messages.isEmpty()) return
    StudAppSearchField(
        text = query,
        onTextChange = onQueryChange,
        placeholder = stringResource(R.string.messages_search_hint),
        clearContentDescription = stringResource(R.string.messages_search_clear),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.s),
    )
}

/**
 * The tab's action menu, in the iOS order: compose, then mark all read and
 * select, then help (and the app settings). For an org without messaging
 * ([actions] null) only help and settings stay.
 */
@Composable
private fun MessagesActionMenu(
    actions: MessagesActions?,
    onSelect: () -> Unit,
    onHelp: () -> Unit,
    onOpenSettings: (() -> Unit)?,
) {
    StudAppHeaderActionMenu(contentDescription = stringResource(R.string.messages_menu)) { dismiss ->
        fun item(run: () -> Unit): () -> Unit = {
            dismiss()
            run()
        }
        if (actions != null) {
            actions.onCompose?.let { compose ->
                StudAppMenuItem(Icons.Outlined.Edit, stringResource(R.string.messages_compose), item(compose))
                HorizontalDivider()
            }
            StudAppMenuItem(
                Icons.Outlined.MarkChatRead,
                stringResource(R.string.messages_mark_all_read),
                item(actions.onMarkAllRead),
            )
            StudAppMenuItem(Icons.Outlined.Checklist, stringResource(R.string.messages_select), item(onSelect))
            HorizontalDivider()
        }
        StudAppMenuItem(Icons.AutoMirrored.Outlined.HelpOutline, stringResource(R.string.messages_help), item(onHelp))
        if (onOpenSettings != null) {
            StudAppMenuItem(Icons.Outlined.Settings, stringResource(R.string.messages_settings), item(onOpenSettings))
        }
    }
}

/**
 * Three-segment filter above the list: Eingang / Gesendet / Ungelesen, on a
 * faint brand strip like the iOS picker. The "Ungelesen" segment carries a
 * small brand dot while something is unread; it answers "is there anything
 * here at all?", the list shows the exact figure.
 */
@Composable
private fun MessagesFilterBar(filter: MessageFilter, unread: Int, onSelect: (MessageFilter) -> Unit) {
    val labels = mapOf(
        MessageFilter.Inbox to stringResource(R.string.messages_filter_inbox),
        MessageFilter.Sent to stringResource(R.string.messages_filter_sent),
        MessageFilter.Unread to stringResource(R.string.messages_filter_unread),
    )
    val dotLabel = stringResource(R.string.messages_filter_unread_dot_a11y)
    StudAppSegmented(
        selection = filter,
        options = listOf(MessageFilter.Inbox, MessageFilter.Sent, MessageFilter.Unread),
        onSelect = onSelect,
        label = { labels.getValue(it) },
        badge = { dotLabel.takeIf { _ -> it == MessageFilter.Unread && unread > 0 } },
        modifier = Modifier
            .fillMaxWidth()
            .background(studAppColors().accent.copy(alpha = FILTER_STRIP_ALPHA))
            .padding(horizontal = Spacing.l, vertical = Spacing.s),
    )
}

/** Brand tint of the strip behind the filter (iOS: brand at 4 %). */
private const val FILTER_STRIP_ALPHA = 0.04f

/**
 * Bottom bar in selection mode (iOS `StudAppEditModeBar`): "Fertig" leaves,
 * the primary action marks the selection read, or with nothing selected every
 * unread message.
 */
@Composable
private fun MessagesEditBar(chrome: MessagesChrome, actions: MessagesActions) {
    val nothingSelected = chrome.selected.isEmpty()
    StudAppEditModeBar(
        leadingTitle = stringResource(R.string.messages_select_done),
        leadingEnabled = true,
        onLeading = chrome::exitSelection,
        // The count also covers picked messages the filter or search hides just now.
        primaryTitle = if (nothingSelected) {
            stringResource(R.string.messages_bulk_mark_all_unread)
        } else {
            stringResource(R.string.messages_bulk_mark_selected, chrome.selected.size)
        },
        primaryEnabled = !nothingSelected || chrome.unread > 0,
        onPrimary = {
            if (nothingSelected) actions.onMarkAllRead() else actions.onMarkSelectedRead(chrome.selected.toList())
            chrome.exitSelection()
        },
        modifier = Modifier.padding(bottom = bottomBarInset()),
    )
}

/** Pull-to-refresh wrapper around the messages list content. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessagesRefreshSection(
    state: MessagesUiState,
    refreshing: Boolean,
    query: String,
    chrome: MessagesChrome,
    actions: MessagesActions,
    modifier: Modifier = Modifier,
) {
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = actions.onRefresh,
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopStart,
    ) {
        MessagesStateContent(state = state, query = query, chrome = chrome, actions = actions)
    }
}

/** Loading / error / unsupported / empty / list dispatch. */
@Composable
private fun MessagesStateContent(
    state: MessagesUiState,
    query: String,
    chrome: MessagesChrome,
    actions: MessagesActions,
) {
    when (state) {
        is MessagesUiState.Loading -> StudAppLoadingIndicator(title = stringResource(R.string.messages_loading))
        is MessagesUiState.Unsupported -> StudAppEmptyState(
            icon = Icons.Outlined.Unsubscribe,
            title = stringResource(R.string.messages_unsupported_title),
            description = stringResource(R.string.messages_unsupported_desc),
        )
        is MessagesUiState.Error -> StudAppErrorState(
            title = stringResource(R.string.messages_error_title),
            message = stringResource(R.string.messages_error_message),
            retryLabel = stringResource(R.string.messages_retry),
            onRetry = actions.onRefresh,
        )
        is MessagesUiState.Loaded -> LoadedMessages(state, query, chrome, actions)
    }
}

/** The loaded list, or the matching empty state (no messages at all, or none for the search). */
@Composable
private fun LoadedMessages(
    state: MessagesUiState.Loaded,
    query: String,
    chrome: MessagesChrome,
    actions: MessagesActions,
) {
    val q = query.trim()
    val shown = if (q.isEmpty()) state.messages else state.messages.filter { it.matches(q) }
    when {
        state.messages.isEmpty() -> StudAppEmptyState(
            icon = Icons.Outlined.Inbox,
            title = stringResource(R.string.messages_empty_title),
            description = stringResource(R.string.messages_empty_desc),
            actionLabel = stringResource(R.string.messages_empty_reload),
            onAction = actions.onRefresh,
        )
        shown.isEmpty() -> StudAppEmptyState(
            icon = Icons.Outlined.Search,
            title = stringResource(R.string.messages_empty_search_title),
            description = stringResource(R.string.messages_empty_search_desc),
        )
        else -> MessageList(
            shown = shown,
            searching = q.isNotEmpty(),
            currentUserId = state.currentUserId,
            chrome = chrome,
            actions = actions.copy(
                onMessageClick = { if (chrome.selectionMode) chrome.toggle(it.id) else actions.onMessageClick(it) },
            ),
            hasOlder = state.hasOlder,
        )
    }
}

/** Local search, like iOS: subject, sender and the plain body. */
private fun Message.matches(query: String): Boolean =
    subject.contains(query, ignoreCase = true) ||
        senderName?.contains(query, ignoreCase = true) == true ||
        body.contains(query, ignoreCase = true)
