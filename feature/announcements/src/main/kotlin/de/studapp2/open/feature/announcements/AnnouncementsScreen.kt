// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.announcements

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.HighlightOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.ui.components.StudAppBackButton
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
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.components.rememberSelectedIds
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * The announcement feed, wired to its view model. [onBack] adds the
 * "Aktuelles" back button the iOS cover shows; null leaves the slot empty.
 */
@Composable
fun AnnouncementsScreen(
    viewModel: AnnouncementsViewModel,
    onItemClick: (Announcement) -> Unit = {},
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val titles by viewModel.courseTitles.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    AnnouncementsContent(
        state = state,
        titles = titles,
        actions = AnnouncementsActions(
            onBack = onBack,
            onRefresh = viewModel::refresh,
            onItemClick = {
                viewModel.markRead(it.id)
                onItemClick(it)
            },
            onMarkRead = viewModel::markRead,
            onMarkAllRead = viewModel::markAllReadInFilter,
        ),
        modifier = modifier,
        refreshing = refreshing,
    )
}

/** What the feed can ask of its host; [onBack] null hides the back button. */
class AnnouncementsActions(
    val onBack: (() -> Unit)? = null,
    val onRefresh: () -> Unit = {},
    val onItemClick: (Announcement) -> Unit = {},
    val onMarkRead: (Collection<String>) -> Unit = {},
    val onMarkAllRead: (query: String) -> Unit = {},
)

/**
 * Stateless feed, laid out like the iOS `AnnouncementsRootView`: nav bar with
 * back button and action menu, the search capsule over a hairline, the
 * clustered cards, and in selection mode the edit bar at the bottom.
 * Previews and snapshots pass the initial query and selection.
 */
@Composable
fun AnnouncementsContent(
    state: AnnouncementsUiState,
    titles: Map<String, String>,
    actions: AnnouncementsActions,
    modifier: Modifier = Modifier,
    refreshing: Boolean = false,
    initialQuery: String = "",
    initialSelection: List<String>? = null,
) {
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var selectionMode by rememberSaveable { mutableStateOf(initialSelection != null) }
    val selected = rememberSelectedIds()
    // Seeds the selection once; saved with it, so a recreation does not add it again.
    rememberSaveable { initialSelection?.let(selected::addAll) ?: false }
    // Mark-all acts on what the list shows, so it needs something unread there.
    val loadedItems = (state as? AnnouncementsUiState.Loaded)?.items
    val bodies = remember(loadedItems) { loadedItems?.let(::searchableBodies).orEmpty() }
    val hasUnread = loadedItems?.let { unreadInFilter(it, query.trim(), titles, bodies).isNotEmpty() } == true
    val selection = FeedSelection(selectionMode, selected) { selectionMode = it }

    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            AnnouncementsHeader(
                onBack = actions.onBack,
                selection = selection,
                hasUnread = hasUnread,
                onMarkAllRead = { actions.onMarkAllRead(query) },
            )
            AnnouncementsSearch(query = query, onQueryChange = { query = it })
            AnnouncementsRefreshSection(
                state = state,
                refreshing = refreshing,
                feed = FeedQuery(query, titles, bodies),
                selection = selection,
                actions = actions,
                modifier = Modifier.weight(1f),
            )
            if (selectionMode) {
                BackHandler(onBack = selection::exit)
                AnnouncementsEditBar(
                    selection = selection,
                    hasUnread = hasUnread,
                    onMarkSelected = actions.onMarkRead,
                    onMarkAll = { actions.onMarkAllRead(query) },
                )
            }
        }
    }
}

/** The search text with what it is matched against. */
internal class FeedQuery(
    val text: String,
    val titles: Map<String, String>,
    val bodies: Map<String, String>,
)

/** Selection mode and the picked ids; [setMode] turns the mode on or off. */
internal class FeedSelection(
    val active: Boolean,
    val selected: SnapshotStateList<String>,
    private val setMode: (Boolean) -> Unit,
) {
    fun toggleMode() = if (active) exit() else enter()

    fun enter() {
        selected.clear()
        setMode(true)
    }

    fun exit() {
        selected.clear()
        setMode(false)
    }

    fun toggle(id: String) {
        if (id in selected) selected.remove(id) else selected.add(id)
    }
}

/** Nav bar: "Aktuelles" back button when hosted as a cover, title, action menu. */
@Composable
private fun AnnouncementsHeader(
    onBack: (() -> Unit)?,
    selection: FeedSelection,
    hasUnread: Boolean,
    onMarkAllRead: () -> Unit,
) {
    var showHelp by rememberSaveable { mutableStateOf(false) }
    if (showHelp) {
        StudAppHelpSheet(
            title = stringResource(R.string.announcements_help_title),
            body = stringResource(R.string.announcements_help_body),
            icon = Icons.Default.Campaign,
            onDismiss = { showHelp = false },
        )
    }
    StudAppMainNavBar(
        title = stringResource(R.string.announcements_title),
        leading = onBack?.let { back ->
            {
                StudAppBackButton(
                    title = stringResource(R.string.announcements_back_home),
                    contentDescription = stringResource(R.string.announcements_back_home_desc),
                    onClick = back,
                )
            }
        },
        trailing = {
            AnnouncementsActionMenu(
                selection = selection,
                hasUnread = hasUnread,
                onMarkAllRead = onMarkAllRead,
                onHelp = { showHelp = true },
            )
        },
    )
}

/**
 * Action menu as on iOS: "Auswählen" (or "Auswahl beenden"), "Alle als gelesen
 * markieren" (dimmed while nothing shown is unread), a divider, "Hilfe".
 */
@Composable
private fun AnnouncementsActionMenu(
    selection: FeedSelection,
    hasUnread: Boolean,
    onMarkAllRead: () -> Unit,
    onHelp: () -> Unit,
) {
    StudAppHeaderActionMenu(contentDescription = stringResource(R.string.announcements_menu)) { dismiss ->
        fun item(run: () -> Unit): () -> Unit = {
            dismiss()
            run()
        }
        StudAppMenuItem(
            icon = if (selection.active) Icons.Outlined.HighlightOff else Icons.Outlined.CheckCircleOutline,
            text = stringResource(
                if (selection.active) R.string.announcements_cancel_selection else R.string.announcements_select,
            ),
            onClick = item(selection::toggleMode),
        )
        StudAppMenuItem(
            icon = Icons.Outlined.Drafts,
            text = stringResource(R.string.announcements_mark_all_read),
            onClick = item(onMarkAllRead),
            enabled = hasUnread,
        )
        HorizontalDivider()
        StudAppMenuItem(
            icon = Icons.AutoMirrored.Outlined.HelpOutline,
            text = stringResource(R.string.announcements_help),
            onClick = item(onHelp),
        )
    }
}

/** The search capsule in the sub bar, always shown (iOS), over a hairline. */
@Composable
private fun AnnouncementsSearch(query: String, onQueryChange: (String) -> Unit) {
    val colors = studAppColors()
    StudAppSearchField(
        text = query,
        onTextChange = onQueryChange,
        placeholder = stringResource(R.string.announcements_search_hint),
        clearContentDescription = stringResource(R.string.announcements_search_clear),
        shape = CircleShape,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Spacing.l, end = Spacing.l, top = Spacing.m, bottom = Spacing.s + 2.dp),
    )
    HorizontalDivider(thickness = 0.5.dp, color = colors.separator)
}

/**
 * Bottom bar in selection mode (iOS `StudAppEditModeBar`): "Fertig" leaves;
 * the primary action marks the selection read, or with nothing selected every
 * unread announcement shown. Like iOS it is dimmed while nothing is unread.
 */
@Composable
private fun AnnouncementsEditBar(
    selection: FeedSelection,
    hasUnread: Boolean,
    onMarkSelected: (Collection<String>) -> Unit,
    onMarkAll: () -> Unit,
) {
    val nothingSelected = selection.selected.isEmpty()
    StudAppEditModeBar(
        leadingTitle = stringResource(R.string.announcements_select_done),
        leadingEnabled = true,
        onLeading = selection::exit,
        primaryTitle = stringResource(
            if (nothingSelected) R.string.announcements_mark_all_read else R.string.announcements_mark_selected_read,
        ),
        primaryEnabled = hasUnread,
        onPrimary = {
            if (nothingSelected) onMarkAll() else onMarkSelected(selection.selected.toList())
            selection.exit()
        },
        modifier = Modifier.padding(bottom = bottomBarInset()),
    )
}

/** Pull-to-refresh around the states; the indicator stays until the sync ends. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnnouncementsRefreshSection(
    state: AnnouncementsUiState,
    refreshing: Boolean,
    feed: FeedQuery,
    selection: FeedSelection,
    actions: AnnouncementsActions,
    modifier: Modifier = Modifier,
) {
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = actions.onRefresh,
        modifier = modifier.fillMaxSize(),
    ) {
        when (state) {
            is AnnouncementsUiState.Loading -> StudAppLoadingIndicator(
                title = stringResource(R.string.announcements_loading),
                contentDescription = stringResource(R.string.announcements_loading_desc),
            )
            is AnnouncementsUiState.Error -> StudAppErrorState(
                title = stringResource(R.string.announcements_error_title),
                message = stringResource(R.string.announcements_error_message),
                retryLabel = stringResource(R.string.announcements_retry),
                onRetry = actions.onRefresh,
            )
            is AnnouncementsUiState.Loaded -> AnnouncementsLoaded(
                items = state.items,
                feed = feed,
                selection = selection,
                actions = actions,
            )
        }
    }
}

/** Loaded state: the empty state, "Keine Treffer" for a search, or the clusters. */
@Composable
private fun AnnouncementsLoaded(
    items: List<Announcement>,
    feed: FeedQuery,
    selection: FeedSelection,
    actions: AnnouncementsActions,
) {
    val trimmed = feed.text.trim()
    val shown = filterAnnouncements(items, trimmed, feed.titles, feed.bodies)
    when {
        items.isEmpty() -> StudAppEmptyState(
            icon = Icons.Default.Campaign,
            title = stringResource(R.string.announcements_empty_title),
            description = stringResource(R.string.announcements_empty_desc),
            actionLabel = stringResource(R.string.announcements_empty_retry),
            onAction = actions.onRefresh,
        )
        shown.isEmpty() -> StudAppEmptyState(
            icon = Icons.Default.Search,
            title = stringResource(R.string.announcements_search_empty_title),
            description = stringResource(R.string.announcements_search_empty_desc),
        )
        else -> AnnouncementClusterList(
            shown = shown,
            titles = feed.titles,
            searching = trimmed.isNotEmpty(),
            selection = selection,
            onOpen = actions.onItemClick,
        )
    }
}
