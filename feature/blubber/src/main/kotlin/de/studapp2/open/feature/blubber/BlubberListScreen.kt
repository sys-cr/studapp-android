// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.ui.components.LoadingView
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppErrorState
import de.studapp2.open.ui.components.StudAppHeaderActionMenu
import de.studapp2.open.ui.components.StudAppHelpSheet
import de.studapp2.open.ui.components.StudAppMainNavBar
import de.studapp2.open.ui.components.StudAppMenuItem
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppSearchField
import de.studapp2.open.ui.components.blubber.BlubberChannelRow
import de.studapp2.open.ui.components.blubber.BlubberChannelSectionHeader
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.components.bottomBarPadding
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * The conversation list, wired to its screen model.
 *
 * @param viewModel Supplies the channels and keeps them current.
 * @param onChannelClick Opens a channel.
 * @param onNewChat Starts a new private chat.
 * @param onClose Leaves the chat surface.
 * @param modifier Layout modifier.
 */
@Composable
fun BlubberListScreen(
    viewModel: BlubberListViewModel,
    onChannelClick: (BlubberThread) -> Unit,
    onNewChat: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val searchText by viewModel.searchText.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    BlubberListContent(
        state = state,
        searchText = searchText,
        searchResults = searchResults,
        actions = BlubberListActions(
            onChannelClick = onChannelClick,
            onSearchChange = viewModel::search,
            onClearSearch = viewModel::clearSearch,
            onRefresh = viewModel::refresh,
            onNewChat = onNewChat,
            onClose = onClose,
        ),
        modifier = modifier,
    )
}

/**
 * The conversation list without a screen model, so previews and snapshots can
 * render every state.
 *
 * @param state What to show.
 * @param searchText Current search term.
 * @param searchResults Server hits; null when no search is running.
 * @param actions What the list can do.
 * @param modifier Layout modifier.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlubberListContent(
    state: BlubberListUiState,
    searchText: String,
    searchResults: List<BlubberChannelItem>?,
    actions: BlubberListActions,
    modifier: Modifier = Modifier,
) {
    val colors = studAppColors()
    StudAppPageBackground(modifier = modifier) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                BlubberListHeader(onClose = actions.onClose)
                StudAppSearchField(
                    text = searchText,
                    onTextChange = actions.onSearchChange,
                    placeholder = stringResource(R.string.blubber_search_hint),
                    clearContentDescription = stringResource(R.string.blubber_search_clear),
                    modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s),
                )
                PullToRefreshBox(
                    isRefreshing = state is BlubberListUiState.Loading,
                    onRefresh = actions.onRefresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    BlubberListBody(state, searchResults, actions)
                }
            }
            if (state is BlubberListUiState.Loaded) {
                FloatingActionButton(
                    onClick = actions.onNewChat,
                    containerColor = colors.accent,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = bottomBarInset())
                        .padding(Spacing.l),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = stringResource(R.string.blubber_new_chat_title),
                    )
                }
            }
        }
    }
}

/** Title bar of the chats, with the way out and the help sheet. */
@Composable
private fun BlubberListHeader(onClose: () -> Unit) {
    var showHelp by rememberSaveable { mutableStateOf(false) }
    if (showHelp) {
        StudAppHelpSheet(
            title = stringResource(R.string.blubber_help_title),
            body = stringResource(R.string.blubber_help_body),
            icon = Icons.Filled.Forum,
            onDismiss = { showHelp = false },
        )
    }
    StudAppMainNavBar(
        title = stringResource(R.string.blubber_title),
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StudAppHeaderActionMenu(contentDescription = stringResource(R.string.blubber_menu)) { dismiss ->
                    StudAppMenuItem(
                        icon = Icons.AutoMirrored.Filled.HelpOutline,
                        text = stringResource(R.string.blubber_help_title),
                        onClick = {
                            dismiss()
                            showHelp = true
                        },
                    )
                }
                StudAppBackButton(
                    title = stringResource(R.string.blubber_close),
                    contentDescription = stringResource(R.string.blubber_close),
                    onClick = onClose,
                )
            }
        },
    )
}

@Composable
private fun BlubberListBody(
    state: BlubberListUiState,
    searchResults: List<BlubberChannelItem>?,
    actions: BlubberListActions,
) {
    when {
        searchResults != null -> BlubberSearchResults(searchResults, actions)
        state is BlubberListUiState.Loading -> LoadingView(stringResource(R.string.blubber_list_loading))
        state is BlubberListUiState.Unsupported -> StudAppEmptyState(
            icon = Icons.Filled.Block,
            title = stringResource(R.string.blubber_unsupported_title),
            description = stringResource(R.string.blubber_unsupported_desc),
        )
        state is BlubberListUiState.Error -> StudAppErrorState(
            title = stringResource(R.string.blubber_list_error_title),
            message = stringResource(R.string.blubber_list_error_message),
            retryLabel = stringResource(R.string.blubber_retry),
            onRetry = actions.onRefresh,
        )
        state is BlubberListUiState.Loaded && state.sections.isEmpty() -> StudAppEmptyState(
            icon = Icons.Filled.Forum,
            title = stringResource(R.string.blubber_list_empty_title),
            description = stringResource(R.string.blubber_list_empty_desc),
        )
        state is BlubberListUiState.Loaded -> BlubberSections(state.sections, actions)
    }
}

@Composable
private fun BlubberSections(sections: List<BlubberListSection>, actions: BlubberListActions) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = bottomBarPadding(PaddingValues(bottom = Spacing.xxxl)),
    ) {
        sections.forEach { section ->
            item(key = "header-${section.contextType.name}") {
                BlubberChannelSectionHeader(
                    kind = section.contextType.kind,
                    title = section.contextType.sectionTitle(),
                    note = section.contextType.sectionNote(),
                )
            }
            items(section.items, key = { it.thread.id }) { item ->
                BlubberChannelListRow(item, actions.onChannelClick)
            }
        }
    }
}

@Composable
private fun BlubberSearchResults(results: List<BlubberChannelItem>, actions: BlubberListActions) {
    if (results.isEmpty()) {
        StudAppEmptyState(
            icon = Icons.Filled.Forum,
            title = stringResource(R.string.blubber_search_empty_title),
            description = stringResource(R.string.blubber_search_empty_desc),
        )
        return
    }
    LazyColumn(Modifier.fillMaxWidth(), contentPadding = bottomBarPadding()) {
        items(results, key = { it.thread.id }) { item ->
            BlubberChannelListRow(item, actions.onChannelClick)
        }
    }
}

@Composable
private fun BlubberChannelListRow(item: BlubberChannelItem, onClick: (BlubberThread) -> Unit) {
    val thread = item.thread
    BlubberChannelRow(
        name = thread.displayName(),
        kind = thread.contextType.kind,
        kindLabel = thread.contextType.kindLabel(),
        previewText = item.previewText,
        activityText = thread.latestActivity?.let { relativeTimeText(it) },
        unreadCount = item.unreadCount,
        unreadLabel = unreadLabel(item.unreadCount),
        openLabel = stringResource(R.string.blubber_a11y_open_channel),
        onClick = { onClick(thread) },
        tint = item.colorGroup?.let { studAppColors().courseGroupColor(it) },
    )
}
