// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.forum

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.forum.ForumDiscussion
import de.studapp2.open.ui.components.LoadingView
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppIconTileSource
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppSearchField
import de.studapp2.open.ui.components.StudAppSymbol
import de.studapp2.open.ui.components.StudAppTargetTile
import de.studapp2.open.ui.components.bottomBarPadding
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

/** The way into the overview, above the person's courses. */
@Composable
fun ForumOverviewCard(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    StudAppTargetTile(
        title = stringResource(R.string.forum_title),
        symbol = StudAppIconTileSource.StudApp(StudAppSymbol.Forum),
        detail = stringResource(R.string.forum_overview_card_detail),
        modifier = modifier
            .clickable(
                onClickLabel = stringResource(UiR.string.ui_a11y_open),
                role = Role.Button,
                onClick = onOpen,
            )
            .testTag("courses.forum"),
    )
}

/**
 * The forums of all current courses in one list, with a thread on top of it.
 * Coming back from a thread asks that thread's course again.
 *
 * @param threadModel Builds the model of a thread from its course and id.
 * @param start A thread to open on top of the list right away.
 * @param onOpenWeb Opens a course's forum on the Stud.IP website; null when the
 *   course has no usable web address.
 */
@Composable
fun ForumOverviewRoot(
    viewModel: ForumOverviewViewModel,
    threadModel: @Composable (courseId: String, discussionId: String) -> ForumThreadViewModel,
    onOpenWeb: (courseId: String) -> (() -> Unit)?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    start: ForumThreadRef? = null,
) {
    var openCourseId by rememberSaveable { mutableStateOf(start?.courseId) }
    var openDiscussionId by rememberSaveable { mutableStateOf(start?.discussionId) }
    val listState = rememberLazyListState()
    val courseId = openCourseId
    val discussionId = openDiscussionId
    if (courseId != null && discussionId != null) {
        ForumThreadScreen(
            viewModel = threadModel(courseId, discussionId),
            onOpenWeb = onOpenWeb(courseId),
            onBack = { openDiscussionId = null },
            modifier = modifier,
        )
        return
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { if (courseId == null) viewModel.load() else viewModel.reload(courseId) }
    ForumOverviewContentView(
        state = state,
        actions = ForumOverviewActions(
            onOpen = {
                openCourseId = it.courseId
                openDiscussionId = it.id
            },
            onSearchChange = viewModel::onSearchChange,
            onScopeChange = viewModel::onScopeChange,
            onOnlyUnreadChange = viewModel::onOnlyUnreadChange,
            onRefresh = { viewModel.load() },
            onBack = onClose,
        ),
        listState = listState,
        modifier = modifier,
    )
}

/** Names one thread of one course. */
data class ForumThreadRef(val courseId: String, val discussionId: String)

/** What the overview can do. */
data class ForumOverviewActions(
    val onOpen: (ForumDiscussion) -> Unit = {},
    val onSearchChange: (String) -> Unit = {},
    val onScopeChange: (ForumScope) -> Unit = {},
    val onOnlyUnreadChange: (Boolean) -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onBack: () -> Unit = {},
)

/** The overview's list with search, scope and the unread filter. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForumOverviewContentView(
    state: ForumOverviewUiState,
    actions: ForumOverviewActions,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    BackHandler(onBack = actions.onBack)
    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            ForumTopBar(title = stringResource(R.string.forum_title), onBack = actions.onBack)
            if (state.content is ForumOverviewContent.Threads) OverviewControls(state, actions)
            PullToRefreshBox(
                isRefreshing = state.isRefreshing && state.content != ForumOverviewContent.Loading,
                onRefresh = actions.onRefresh,
                modifier = Modifier.weight(1f),
            ) {
                when (val content = state.content) {
                    ForumOverviewContent.Loading -> LoadingView()
                    ForumOverviewContent.WebOnly -> PullableState {
                        StudAppEmptyState(
                            icon = Icons.Outlined.Language,
                            title = stringResource(R.string.forum_overview_web_only_title),
                            description = stringResource(R.string.forum_overview_web_only_desc),
                            modifier = Modifier.testTag("forum.overview.web_only"),
                        )
                    }
                    ForumOverviewContent.Error -> PullableState { ForumError(actions.onRefresh, onOpenWeb = null) }
                    is ForumOverviewContent.Threads -> OverviewThreads(content, actions, listState)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverviewControls(state: ForumOverviewUiState, actions: ForumOverviewActions) {
    Column(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.xs)) {
        StudAppSearchField(
            text = state.searchText,
            onTextChange = actions.onSearchChange,
            placeholder = stringResource(R.string.forum_overview_search),
            clearContentDescription = stringResource(R.string.forum_search_clear),
        )
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            ForumScope.entries.forEach { scope ->
                CheckChip(stringResource(scope.label), state.scope == scope, "forum.scope.${scope.name}") {
                    actions.onScopeChange(scope)
                }
            }
            CheckChip(stringResource(R.string.forum_only_unread), state.onlyUnread, "forum.only_unread") {
                actions.onOnlyUnreadChange(!state.onlyUnread)
            }
        }
    }
}

@Composable
private fun CheckChip(label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
        } else {
            null
        },
        modifier = Modifier.testTag(tag),
    )
}

private val ForumScope.label: Int
    get() = when (this) {
        ForumScope.All -> R.string.forum_scope_all
        ForumScope.Mine -> R.string.forum_scope_mine
        ForumScope.Subscribed -> R.string.forum_scope_subscribed
    }

@Composable
private fun OverviewThreads(
    content: ForumOverviewContent.Threads,
    actions: ForumOverviewActions,
    listState: LazyListState,
) {
    if (content.empty != null) {
        PullableState {
            OverviewEmpty(content.empty)
            if (content.webOnlyCourses > 0) WebOnlyNote(content.webOnlyCourses, Modifier.padding(Spacing.l))
        }
        return
    }
    LazyColumn(
        Modifier.fillMaxSize().testTag("forum.overview.threads"),
        state = listState,
        contentPadding = bottomBarPadding(PaddingValues(horizontal = Spacing.l, vertical = Spacing.s)),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        if (content.isStale) item(key = "stale") { ForumStaleBanner() }
        items(content.threads, key = { it.thread.id }) { ThreadRow(it, actions.onOpen) }
        if (content.webOnlyCourses > 0) {
            item(key = "web_only") { WebOnlyNote(content.webOnlyCourses) }
        }
    }
}

@Composable
private fun WebOnlyNote(courses: Int, modifier: Modifier = Modifier) {
    Text(
        pluralStringResource(R.plurals.forum_overview_web_only_courses, courses, courses),
        modifier = modifier,
        style = MaterialTheme.typography.bodySmall,
        color = studAppColors().onSurfaceVariant,
    )
}

@Composable
private fun OverviewEmpty(empty: ForumOverviewEmpty) {
    val (title, description) = when (empty) {
        ForumOverviewEmpty.NoThreads -> R.string.forum_empty_title to R.string.forum_overview_empty_desc
        ForumOverviewEmpty.NothingMine -> R.string.forum_overview_mine_title to R.string.forum_overview_mine_desc
        ForumOverviewEmpty.NothingSubscribed ->
            R.string.forum_overview_subscribed_title to R.string.forum_overview_subscribed_desc
        ForumOverviewEmpty.NoMatches -> R.string.forum_no_matches_title to R.string.forum_overview_no_matches_desc
        ForumOverviewEmpty.NothingUnread ->
            R.string.forum_nothing_unread_title to R.string.forum_overview_nothing_unread_desc
        ForumOverviewEmpty.OnlyHidden -> R.string.forum_only_hidden_title to R.string.forum_only_hidden_desc
    }
    StudAppEmptyState(
        icon = Icons.Outlined.Forum,
        title = stringResource(title),
        description = stringResource(description),
    )
}
