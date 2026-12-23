// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SpeakerNotesOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.blubber.BlubberContextType
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppErrorState
import de.studapp2.open.ui.components.StudAppHelpSheet
import de.studapp2.open.ui.components.StudAppLoadingIndicator
import de.studapp2.open.ui.components.StudAppMainNavBar
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppSearchField
import de.studapp2.open.ui.components.blubber.BlubberChannelRow
import de.studapp2.open.ui.components.blubber.BlubberChannelSectionHeader
import de.studapp2.open.ui.components.bottomBarPadding
import de.studapp2.open.ui.theme.HitTarget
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
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    BlubberListContent(
        state = state,
        isRefreshing = isRefreshing,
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
 * @param isRefreshing Whether a pull-to-refresh is running.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlubberListContent(
    state: BlubberListUiState,
    searchText: String,
    searchResults: List<BlubberChannelItem>?,
    actions: BlubberListActions,
    modifier: Modifier = Modifier,
    isRefreshing: Boolean = false,
) {
    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            BlubberListHeader(onClose = actions.onClose, onNewChat = actions.onNewChat)
            StudAppSearchField(
                text = searchText,
                onTextChange = actions.onSearchChange,
                placeholder = stringResource(R.string.blubber_search_hint),
                clearContentDescription = stringResource(R.string.blubber_search_clear),
                modifier = Modifier.padding(start = Spacing.l, end = Spacing.l, top = Spacing.s, bottom = Spacing.s),
            )
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = actions.onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                BlubberListBody(state, searchResults, actions)
            }
        }
    }
}

/** Title bar of the chats: the way out, a new chat and the help sheet. */
@Composable
private fun BlubberListHeader(onClose: () -> Unit, onNewChat: () -> Unit) {
    var showHelp by rememberSaveable { mutableStateOf(false) }
    if (showHelp) {
        StudAppHelpSheet(
            title = stringResource(R.string.blubber_help_title),
            body = stringResource(R.string.blubber_help_body),
            icon = Icons.Outlined.Forum,
            onDismiss = { showHelp = false },
        )
    }
    StudAppMainNavBar(
        title = stringResource(R.string.blubber_title),
        leading = {
            StudAppBackButton(
                title = stringResource(R.string.blubber_close),
                contentDescription = stringResource(R.string.blubber_close_a11y),
                onClick = onClose,
            )
        },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BlubberToolbarButton(
                    icon = ImageVector.vectorResource(R.drawable.ic_blubber_new_chat),
                    contentDescription = stringResource(R.string.blubber_new_chat_title),
                    onClick = onNewChat,
                )
                BlubberToolbarButton(
                    icon = Icons.AutoMirrored.Outlined.HelpOutline,
                    contentDescription = stringResource(R.string.blubber_help),
                    onClick = { showHelp = true },
                )
            }
        },
    )
}

/** An icon-only bar button in the accent colour, with the full touch target. */
@Composable
internal fun BlubberToolbarButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(HitTarget.minimum)) {
        Icon(imageVector = icon, contentDescription = contentDescription, tint = studAppColors().accent)
    }
}

@Composable
private fun BlubberListBody(
    state: BlubberListUiState,
    searchResults: List<BlubberChannelItem>?,
    actions: BlubberListActions,
) {
    when {
        searchResults != null -> BlubberSearchResults(searchResults, actions)
        state is BlubberListUiState.Loading -> StudAppLoadingIndicator(stringResource(R.string.blubber_list_loading))
        state is BlubberListUiState.Unsupported -> StudAppEmptyState(
            icon = Icons.Outlined.SpeakerNotesOff,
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
            icon = Icons.Outlined.Forum,
            title = stringResource(R.string.blubber_list_empty_title),
            description = stringResource(R.string.blubber_list_empty_desc),
        )
        state is BlubberListUiState.Loaded -> BlubberSections(state.sections, actions)
    }
}

/** Spacing of the list: cards a little apart, clear of the screen edges. */
private val listPadding = PaddingValues(start = Spacing.l, end = Spacing.l, bottom = Spacing.xl)

@Composable
private fun BlubberSections(sections: List<BlubberListSection>, actions: BlubberListActions) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = bottomBarPadding(listPadding),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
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
            icon = Icons.Outlined.Search,
            title = stringResource(R.string.blubber_search_empty_title),
            description = stringResource(R.string.blubber_search_empty_desc),
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = bottomBarPadding(listPadding),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        items(results, key = { it.thread.id }) { item ->
            BlubberChannelListRow(item, actions.onChannelClick)
        }
    }
}

@Composable
private fun BlubberChannelListRow(item: BlubberChannelItem, onClick: (BlubberThread) -> Unit) {
    val thread = item.thread
    BlubberChannelRow(
        name = thread.name,
        kind = thread.contextType.kind,
        kindLabel = thread.contextType.kindLabel(),
        detailText = thread.detailText(),
        previewText = item.previewText,
        activityText = thread.latestActivity?.let { relativeTimeText(it) },
        unreadCount = item.unreadCount,
        unreadLabel = unreadLabel(item.unreadCount),
        openLabel = stringResource(R.string.blubber_a11y_open_channel),
        onClick = { onClick(thread) },
        tint = courseTint(item),
    )
}

/**
 * Course channels carry the course colour used across the app: the group the
 * user gave the course, otherwise the colour derived from its id.
 */
@Composable
private fun courseTint(item: BlubberChannelItem): Color? {
    val courseId = item.thread.contextId
    if (item.thread.contextType != BlubberContextType.COURSE || courseId == null) return null
    return studAppColors().colorForCourse(item.colorGroup, courseId)
}
