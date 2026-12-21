// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.announcements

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.ui.components.LoadingView
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppErrorState
import de.studapp2.open.ui.components.StudAppHeaderActionMenu
import de.studapp2.open.ui.components.StudAppHelpSheet
import de.studapp2.open.ui.components.StudAppMainNavBar
import de.studapp2.open.ui.components.StudAppMenuItem
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppRelativeTimestamp
import de.studapp2.open.ui.components.StudAppSearchField
import de.studapp2.open.ui.components.WidgetCard
import de.studapp2.open.ui.components.bottomBarPadding
import de.studapp2.open.ui.components.htmlToPlainText
import de.studapp2.open.ui.components.rememberSelectedIds
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnnouncementsScreen(
    viewModel: AnnouncementsViewModel,
    onItemClick: (Announcement) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val markAllLabel = stringResource(R.string.announcements_mark_all_read)
    val titles by viewModel.courseTitles.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    // "Mark all as read" acts on what the list shows, so it is offered only
    // while the current filter leaves something unread.
    val loadedItems = (state as? AnnouncementsUiState.Loaded)?.items
    val bodies = remember(loadedItems) { loadedItems?.let(::searchableBodies).orEmpty() }
    val hasUnread = loadedItems?.let { unreadInFilter(it, query.trim(), titles, bodies).isNotEmpty() } == true
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    val selected = rememberSelectedIds()
    var showHelp by remember { mutableStateOf(false) }
    if (showHelp) {
        AnnouncementsHelpSheet(onDismiss = { showHelp = false })
    }

    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            StudAppMainNavBar(
                title = stringResource(R.string.announcements_title),
                trailing = {
                    AnnouncementsOverflowMenu(
                        hasUnread = hasUnread,
                        markAllLabel = markAllLabel,
                        onSelect = {
                            selected.clear()
                            selectionMode = true
                        },
                        onMarkAllRead = { viewModel.markAllReadInFilter(query) },
                        onHelp = { showHelp = true },
                    )
                },
            )
            if (selectionMode) {
                BackHandler {
                    selectionMode = false
                    selected.clear()
                }
                // With nothing selected the primary action marks every unread
                // announcement the list shows, as the iOS edit bar does.
                SelectionActionRow(
                    hasSelection = selected.isNotEmpty(),
                    canMark = selected.isNotEmpty() || hasUnread,
                    onMark = {
                        if (selected.isEmpty()) {
                            viewModel.markAllReadInFilter(query)
                        } else {
                            selected.forEach { viewModel.markRead(it) }
                        }
                        selectionMode = false
                        selected.clear()
                    },
                    onDone = {
                        selectionMode = false
                        selected.clear()
                    },
                )
            }
            if (!selectionMode) {
                StudAppSearchField(
                    text = query,
                    onTextChange = { query = it },
                    placeholder = stringResource(R.string.announcements_search_hint),
                    clearContentDescription = stringResource(R.string.announcements_search_clear),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.s),
                )
            }
            AnnouncementsRefreshSection(
                state = state,
                query = query,
                titles = titles,
                bodies = bodies,
                selectionMode = selectionMode,
                selected = selected,
                onRefresh = viewModel::refresh,
                onItemClick = {
                    viewModel.markRead(it.id)
                    onItemClick(it)
                },
                onToggleSelected = { id -> if (id in selected) selected.remove(id) else selected.add(id) },
            )
        }
    }
}

/** Pull-to-refresh wrapper around the clustered announcements list. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnnouncementsRefreshSection(
    state: AnnouncementsUiState,
    query: String,
    titles: Map<String, String>,
    bodies: Map<String, String>,
    selectionMode: Boolean,
    selected: SnapshotStateList<String>,
    onRefresh: () -> Unit,
    onItemClick: (Announcement) -> Unit,
    onToggleSelected: (String) -> Unit,
) {
    PullToRefreshBox(
        isRefreshing = state is AnnouncementsUiState.Loading,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        AnnouncementsContent(
            state = state,
            query = query,
            titles = titles,
            bodies = bodies,
            selectionMode = selectionMode,
            selected = selected,
            onRetry = onRefresh,
            onItemClick = onItemClick,
            onToggleSelected = onToggleSelected,
        )
    }
}

/** Help bottom-sheet explaining the announcements screen. */
@Composable
private fun AnnouncementsHelpSheet(onDismiss: () -> Unit) {
    StudAppHelpSheet(
        title = stringResource(R.string.announcements_help_title),
        body = stringResource(R.string.announcements_help_body),
        icon = Icons.Default.Campaign,
        onDismiss = onDismiss,
    )
}

/** Overflow action menu: Select · Mark all read · Help (mirrors iOS). */
@Composable
private fun AnnouncementsOverflowMenu(
    hasUnread: Boolean,
    markAllLabel: String,
    onSelect: () -> Unit,
    onMarkAllRead: () -> Unit,
    onHelp: () -> Unit,
) {
    StudAppHeaderActionMenu(
        contentDescription = stringResource(R.string.announcements_menu),
    ) { dismiss ->
        StudAppMenuItem(
            icon = Icons.Default.CheckCircle,
            text = stringResource(R.string.announcements_select),
            onClick = {
                dismiss()
                onSelect()
            },
        )
        if (hasUnread) {
            StudAppMenuItem(
                icon = Icons.Default.DoneAll,
                text = markAllLabel,
                onClick = {
                    dismiss()
                    onMarkAllRead()
                },
            )
        }
        HorizontalDivider()
        StudAppMenuItem(
            icon = Icons.Default.HelpOutline,
            text = stringResource(R.string.announcements_help),
            onClick = {
                dismiss()
                onHelp()
            },
        )
    }
}

/** Action row shown in selection mode: mark selected (or, with none selected, all shown) read / done. */
@Composable
private fun SelectionActionRow(hasSelection: Boolean, canMark: Boolean, onMark: () -> Unit, onDone: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onMark, enabled = canMark) {
            val label = if (hasSelection) {
                R.string.announcements_mark_selected_read
            } else {
                R.string.announcements_mark_all_read
            }
            Text(stringResource(label))
        }
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onDone) {
            Text(stringResource(R.string.announcements_select_done))
        }
    }
}

/** Loading / error / clustered-list dispatch for the announcements screen. */
@Composable
private fun AnnouncementsContent(
    state: AnnouncementsUiState,
    query: String,
    titles: Map<String, String>,
    bodies: Map<String, String>,
    selectionMode: Boolean,
    selected: SnapshotStateList<String>,
    onRetry: () -> Unit,
    onItemClick: (Announcement) -> Unit,
    onToggleSelected: (String) -> Unit,
) {
    when (val s = state) {
        is AnnouncementsUiState.Loading -> LoadingView()
        is AnnouncementsUiState.Error -> StudAppErrorState(
            title = stringResource(R.string.announcements_error_title),
            message = stringResource(R.string.announcements_error_message),
            retryLabel = stringResource(R.string.announcements_retry),
            onRetry = onRetry,
        )
        is AnnouncementsUiState.Loaded -> AnnouncementsLoaded(
            items = s.items,
            query = query,
            titles = titles,
            bodies = bodies,
            selectionMode = selectionMode,
            selected = selected,
            onItemClick = onItemClick,
            onToggleSelected = onToggleSelected,
        )
    }
}

/** Loaded state: empty placeholder or the clustered announcement list. */
@Composable
private fun AnnouncementsLoaded(
    items: List<Announcement>,
    query: String,
    titles: Map<String, String>,
    bodies: Map<String, String>,
    selectionMode: Boolean,
    selected: SnapshotStateList<String>,
    onItemClick: (Announcement) -> Unit,
    onToggleSelected: (String) -> Unit,
) {
    val trimmedQuery = query.trim()
    val shown = filterAnnouncements(items, trimmedQuery, titles, bodies)
    if (shown.isEmpty()) {
        if (trimmedQuery.isNotEmpty()) {
            StudAppEmptyState(
                icon = Icons.Default.Search,
                title = stringResource(R.string.announcements_search_empty_title),
                description = stringResource(R.string.announcements_search_empty_desc),
            )
        } else {
            StudAppEmptyState(
                icon = Icons.Default.Campaign,
                title = stringResource(R.string.announcements_empty_title),
                description = stringResource(R.string.announcements_empty_desc),
            )
        }
        return
    }
    val globalTitle = stringResource(R.string.announcements_cluster_global)
    val unknownTitle = stringResource(R.string.announcements_cluster_unknown_course)
    val clusters = remember(shown, titles) { clusterAnnouncements(shown, titles, globalTitle, unknownTitle) }
    val expanded = remember { mutableStateListOf<String>() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = bottomBarPadding()) {
        clusters.forEach { cluster ->
            item(key = "h-${cluster.id}") { ClusterHeader(cluster.title, cluster.isGlobal) }
            // Crop each cluster to the initial limit + a "Mehr laden" row; a search
            // query (non-empty) expands everything so every match stays visible.
            val isCropped = query.isBlank() && cluster.id !in expanded
            val visible = if (isCropped) cluster.items.take(CLUSTER_INITIAL_LIMIT) else cluster.items
            items(visible, key = { it.id }) { item ->
                AnnouncementCard(
                    item = item,
                    selectionMode = selectionMode,
                    isSelected = item.id in selected,
                    onClick = {
                        if (selectionMode) onToggleSelected(item.id) else onItemClick(item)
                    },
                )
            }
            val hidden = cluster.items.size - visible.size
            if (hidden > 0) {
                item(key = "more-${cluster.id}") {
                    LoadMoreRow(onClick = { expanded.add(cluster.id) })
                }
            }
        }
    }
}

/** Initial visible row count per cluster before "Mehr laden". Matches iOS. */
private const val CLUSTER_INITIAL_LIMIT = 4

/** Brand-filled "Mehr laden" expand row revealing the rest of a cropped cluster. */
@Composable
private fun LoadMoreRow(onClick: () -> Unit) {
    val colors = studAppColors()
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.l, vertical = Spacing.xs)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.accent)
            .clickable(
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = Spacing.m, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Default.MoreHoriz,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.padding(end = Spacing.s))
        Text(
            stringResource(R.string.announcements_load_more),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
        )
    }
}

@Composable
private fun AnnouncementCard(
    item: Announcement,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
) {
    val colors = studAppColors()
    // Plain-text body snippet for the 2-line preview (HTML stripped).
    val snippet = remember(item.content) {
        htmlToPlainText(item.content).takeIf { it.isNotBlank() }
    }
    val openLabel = stringResource(UiR.string.ui_a11y_open_announcement)
    WidgetCard(
        cornerRadius = Radius.listRow,
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.l, vertical = Spacing.xs)
            .clickable(
                onClickLabel = if (selectionMode) null else openLabel,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = item.title },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AnnouncementLeadingIndicator(
                selectionMode = selectionMode,
                isSelected = isSelected,
                isRead = item.isRead,
            )
            Column(Modifier.weight(1f)) {
                // Read state carried by weight + dot only; title colour stays
                // at full onBackground (no dimming), matching iOS .primary.
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (item.isRead) FontWeight.Normal else FontWeight.Bold,
                    color = colors.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                snippet?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                StudAppRelativeTimestamp(epochSeconds = item.mkdate)
            }
            if (!selectionMode) {
                Spacer(Modifier.padding(end = Spacing.xs))
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant.copy(alpha = 0.8f),
                )
            }
        }
    }
}

/** Leading checkbox (selection mode) or unread dot for an announcement row. */
@Composable
private fun AnnouncementLeadingIndicator(selectionMode: Boolean, isSelected: Boolean, isRead: Boolean) {
    val colors = studAppColors()
    if (selectionMode) {
        Icon(
            if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (isSelected) colors.accent else colors.onSurfaceVariant,
        )
        Spacer(Modifier.padding(end = Spacing.s))
    }
    if (!isRead) {
        val unreadLabel = stringResource(R.string.announcement_unread)
        // Status conveyed by the dot AND the bold title (not colour alone);
        // the dot also carries a text label for screen readers.
        Box(
            Modifier
                .padding(end = Spacing.s)
                .size(8.dp)
                .clip(CircleShape)
                .background(colors.accent)
                .semantics { contentDescription = unreadLabel },
        )
    }
}

@Composable
private fun ClusterHeader(title: String, isGlobal: Boolean) {
    val colors = studAppColors()
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = Spacing.l, end = Spacing.l, top = Spacing.m, bottom = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (isGlobal) Icons.Default.AccountBalance else Icons.Default.School,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.padding(end = Spacing.xs))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
    }
}
