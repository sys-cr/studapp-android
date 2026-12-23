// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.forum

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.forum.ForumDiscussion
import de.studapp2.open.ui.components.LoadingView
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppRimSurface
import de.studapp2.open.ui.components.StudAppSearchField
import de.studapp2.open.ui.components.bottomBarPadding
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

/** The threads of a course as one list, with search, order and the unread filter. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForumListContentView(
    state: ForumListUiState,
    actions: ForumListActions,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    BackHandler(onBack = actions.onBack)
    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            ForumTopBar(title = stringResource(R.string.forum_title), onBack = actions.onBack)
            if (state.content is ForumListContent.Threads) ListControls(state, actions)
            PullToRefreshBox(
                isRefreshing = state.isRefreshing && state.content != ForumListContent.Loading,
                onRefresh = actions.onRefresh,
                modifier = Modifier.weight(1f),
            ) {
                when (val content = state.content) {
                    ForumListContent.Loading -> LoadingView()
                    ForumListContent.WebFallback -> PullableState { ForumWebFallback(actions.onOpenWeb) }
                    ForumListContent.Error -> PullableState { ForumError(actions.onRefresh, actions.onOpenWeb) }
                    is ForumListContent.Threads -> Threads(content, actions, listState)
                }
            }
        }
    }
}

/** A state that fills the page and can still be pulled to read again. */
@Composable
internal fun PullableState(content: @Composable () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = bottomBarPadding()) {
        item { Box(Modifier.fillParentMaxSize()) { content() } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListControls(state: ForumListUiState, actions: ForumListActions) {
    Column(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.xs)) {
        StudAppSearchField(
            text = state.searchText,
            onTextChange = actions.onSearchChange,
            placeholder = stringResource(R.string.forum_search),
            clearContentDescription = stringResource(R.string.forum_search_clear),
        )
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.Center,
        ) {
            SortMenu(state.sort, actions.onSortChange)
            FilterChip(
                selected = state.onlyUnread,
                onClick = { actions.onOnlyUnreadChange(!state.onlyUnread) },
                label = { Text(stringResource(R.string.forum_only_unread)) },
                leadingIcon = if (state.onlyUnread) {
                    { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                } else {
                    null
                },
                modifier = Modifier.testTag("forum.only_unread"),
            )
        }
    }
}

@Composable
private fun SortMenu(sort: ForumSort, onChange: (ForumSort) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val current = stringResource(sort.label)
    val spoken = stringResource(R.string.forum_sort_a11y, current)
    Box {
        TextButton(onClick = { expanded = true }) {
            Text(current, Modifier.clearAndSetSemantics { contentDescription = spoken })
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ForumSort.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(stringResource(option.label)) },
                    leadingIcon = if (option == sort) {
                        { Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.forum_sort_selected)) }
                    } else {
                        null
                    },
                    onClick = {
                        expanded = false
                        onChange(option)
                    },
                )
            }
        }
    }
}

private val ForumSort.label: Int
    get() = when (this) {
        ForumSort.Activity -> R.string.forum_sort_activity
        ForumSort.Created -> R.string.forum_sort_created
    }

@Composable
private fun Threads(content: ForumListContent.Threads, actions: ForumListActions, listState: LazyListState) {
    if (content.empty != null) {
        PullableState { EmptyList(content.empty) }
        return
    }
    LazyColumn(
        Modifier.fillMaxSize().testTag("forum.threads"),
        state = listState,
        contentPadding = bottomBarPadding(PaddingValues(horizontal = Spacing.l, vertical = Spacing.s)),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        if (content.isStale) item(key = "stale") { ForumStaleBanner() }
        items(content.threads, key = { it.thread.id }) { ThreadRow(it, actions.onOpen) }
    }
}

@Composable
private fun EmptyList(empty: ForumListEmpty) {
    val (title, description) = when (empty) {
        ForumListEmpty.NoThreads -> R.string.forum_empty_title to R.string.forum_empty_desc
        ForumListEmpty.NoMatches -> R.string.forum_no_matches_title to R.string.forum_no_matches_desc
        ForumListEmpty.NothingUnread -> R.string.forum_nothing_unread_title to R.string.forum_nothing_unread_desc
        ForumListEmpty.OnlyHidden -> R.string.forum_only_hidden_title to R.string.forum_only_hidden_desc
    }
    StudAppEmptyState(
        icon = Icons.Outlined.Forum,
        title = stringResource(title),
        description = stringResource(description),
    )
}

/** One thread; screen readers get the whole card as one sentence with its counts. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ThreadRow(item: ForumThreadItem, onOpen: (ForumDiscussion) -> Unit) {
    val colors = studAppColors()
    val thread = item.thread
    val spoken = spokenThread(item)
    StudAppRimSurface(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(UiR.string.ui_a11y_open), role = Role.Button) { onOpen(thread) }
            .testTag("forum.thread.${thread.id}"),
    ) {
        Column(
            Modifier.padding(Spacing.l).clearAndSetSemantics { contentDescription = spoken },
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            if (thread.isSticky || thread.isClosed || thread.typeName != null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    if (thread.isSticky) MarkerLabel(Icons.Filled.PushPin, stringResource(R.string.forum_sticky))
                    if (thread.isClosed) MarkerLabel(Icons.Outlined.Lock, stringResource(R.string.forum_closed))
                    thread.typeName?.let { TypeLabel(it) }
                }
            }
            item.courseTitle?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            }
            Text(
                thread.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.onBackground,
                maxLines = TITLE_LINES,
                overflow = TextOverflow.Ellipsis,
            )
            thread.authorName?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    forumTimeText(thread.activityAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (item.unreadCount > 0) UnreadCount(item.unreadCount)
                Icon(
                    Icons.AutoMirrored.Outlined.Chat,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(Spacing.xs))
                Text(
                    item.postingsCount.toString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun UnreadCount(count: Int) {
    val colors = studAppColors()
    Box(Modifier.size(8.dp).background(colors.accent, CircleShape))
    Spacer(Modifier.width(Spacing.xs))
    Text(
        stringResource(R.string.forum_unread_short, count),
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Bold,
        color = colors.accentOnSoft,
    )
    Spacer(Modifier.width(Spacing.m))
}

/** A state of a thread as symbol and word, never by the symbol alone. */
@Composable
internal fun MarkerLabel(icon: ImageVector, text: String) {
    val colors = studAppColors()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(Spacing.xs))
        Text(text, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
    }
}

@Composable
private fun TypeLabel(name: String) {
    val colors = studAppColors()
    Text(
        name,
        style = MaterialTheme.typography.labelMedium,
        color = colors.accentOnSoft,
        modifier = Modifier
            .background(colors.accentSoft, RoundedCornerShape(percent = 50))
            .padding(horizontal = Spacing.s, vertical = Spacing.xxs),
    )
}

@Composable
private fun spokenThread(item: ForumThreadItem): String = listOfNotNull(
    item.thread.title,
    item.courseTitle,
    item.thread.typeName,
    item.thread.authorName,
    stringResource(R.string.forum_sticky).takeIf { item.thread.isSticky },
    stringResource(R.string.forum_closed).takeIf { item.thread.isClosed },
    pluralStringResource(R.plurals.forum_postings_a11y, item.postingsCount, item.postingsCount),
    pluralStringResource(R.plurals.forum_unread_a11y, item.unreadCount, item.unreadCount)
        .takeIf { item.unreadCount > 0 },
    forumTimeText(item.thread.activityAt),
).joinToString(", ")

private const val TITLE_LINES = 3
