// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.catalogue

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.CatalogueNode
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.feature.catalogue.CatalogueViewModel.SearchUiState
import de.studapp2.open.ui.components.LoadingView
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppErrorState
import de.studapp2.open.ui.components.StudAppLoadingIndicator
import de.studapp2.open.ui.components.StudAppSearchField
import de.studapp2.open.ui.components.bottomBarPadding
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.StudAppColors
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

/** Minimum query length the Stud.IP search accepts; shorter queries browse the tree. */
private const val MIN_QUERY_LENGTH = 3

/**
 * Catalogue / VV content – a semester picker stacked over a single search field
 * that auto-switches: a query of three or more characters shows the full-text
 * search results, an empty/short query shows the browse tree. Both search and
 * browse are scoped to the picked semester. Mirrors the iOS Courses root, which
 * has no inner mode toggle. Renders **without** its own nav bar/background – it
 * is embedded under the Courses-tab chrome (the outer "Verzeichnis" segment).
 */
@Composable
fun CatalogueContent(
    viewModel: CatalogueViewModel,
    onOpenCourse: (Course) -> Unit,
    modifier: Modifier = Modifier,
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val isSearch = query.trim().length >= MIN_QUERY_LENGTH

    // Load the browse tree the first time we render it (outside a search).
    LaunchedEffect(isSearch) { if (!isSearch) viewModel.ensureTreeLoaded() }

    val semesters by viewModel.semesters.collectAsStateWithLifecycle()
    val selectedId by viewModel.selectedSemesterId.collectAsStateWithLifecycle()
    val selectedTitle by viewModel.selectedSemesterTitle.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val searching by viewModel.searching.collectAsStateWithLifecycle()
    val nodes by viewModel.nodes.collectAsStateWithLifecycle()
    val courses by viewModel.nodeCourses.collectAsStateWithLifecycle()
    val path by viewModel.path.collectAsStateWithLifecycle()
    val treeLoading by viewModel.treeLoading.collectAsStateWithLifecycle()
    val treeError by viewModel.treeError.collectAsStateWithLifecycle()
    CatalogueContent(
        state = CatalogueState(
            semesters = CatalogueSemesters(semesters, selectedId, selectedTitle),
            query = query,
            search = CatalogueSearch(searchState, searching),
            tree = CatalogueTree(path, nodes, courses, treeLoading, treeError),
        ),
        actions = CatalogueActions(
            onSelectSemester = viewModel::selectSemester,
            onQueryChange = viewModel::setQuery,
            onRetrySearch = viewModel::retrySearch,
            onRetryTree = viewModel::retryTree,
            onEnterNode = viewModel::enterNode,
            onTreeBack = { viewModel.treeBack() },
            onOpenCourse = onOpenCourse,
        ),
        modifier = modifier,
    )
}

/** The semesters the catalogue can show and the one it shows. */
data class CatalogueSemesters(
    val all: List<Semester>,
    val selectedId: String?,
    val selectedTitle: String?,
)

/** The full-text search: its outcome and whether a request is running. */
data class CatalogueSearch(
    val state: SearchUiState,
    val searching: Boolean,
)

/** The study-area tree at the current level. */
data class CatalogueTree(
    val path: List<CatalogueNode>,
    val nodes: List<CatalogueNode>,
    val courses: List<Course>,
    val loading: Boolean,
    val error: Boolean,
)

/** Everything the catalogue shows. */
data class CatalogueState(
    val semesters: CatalogueSemesters,
    val query: String,
    val search: CatalogueSearch,
    val tree: CatalogueTree,
)

/** What the catalogue can lead to. */
class CatalogueActions(
    val onSelectSemester: (String) -> Unit = {},
    val onQueryChange: (String) -> Unit = {},
    val onRetrySearch: () -> Unit = {},
    val onRetryTree: () -> Unit = {},
    val onEnterNode: (CatalogueNode) -> Unit = {},
    val onTreeBack: () -> Unit = {},
    val onOpenCourse: (Course) -> Unit = {},
)

/** Stateless catalogue, driven entirely by [state]. */
@Composable
fun CatalogueContent(
    state: CatalogueState,
    actions: CatalogueActions,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize()) {
        // Sub bar as on iOS: picker over the search field, closed by a hairline.
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            SemesterPicker(state.semesters, actions.onSelectSemester)
            StudAppSearchField(
                text = state.query,
                onTextChange = actions.onQueryChange,
                placeholder = stringResource(R.string.catalogue_search_placeholder),
                clearContentDescription = stringResource(R.string.catalogue_search_clear),
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = studAppColors().separator)
        if (state.query.trim().length >= MIN_QUERY_LENGTH) {
            SearchResults(state.search, state.query.trim(), actions)
        } else {
            BrowseTree(state.tree, actions)
        }
    }
}

/**
 * Menu-style semester picker driving both search and browse. A menu (not a
 * segmented control) because the semester count grows over time and would blow
 * past the 320 dp mobile floor as segments. Mirrors the iOS catalogue picker.
 */
@Composable
private fun SemesterPicker(semesters: CatalogueSemesters, onSelect: (String) -> Unit) {
    if (semesters.all.isEmpty()) return
    val colors = studAppColors()
    var expanded by remember { mutableStateOf(false) }
    val a11yLabel = stringResource(R.string.catalogue_semester_a11y)
    val shape = RoundedCornerShape(10.dp)

    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = HitTarget.minimum)
                .clip(shape)
                .background(colors.backgroundSecondary)
                .clickable(onClickLabel = a11yLabel, role = Role.Button) { expanded = true }
                .padding(horizontal = Spacing.m, vertical = Spacing.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            Icon(
                Icons.Default.CalendarMonth,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = semesters.selectedTitle ?: stringResource(R.string.catalogue_semester_fallback),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = colors.onBackground,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.Default.UnfoldMore,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(16.dp),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            semesters.all.forEach { semester ->
                DropdownMenuItem(
                    text = { Text(semester.title) },
                    onClick = {
                        expanded = false
                        onSelect(semester.id)
                    },
                    leadingIcon = {
                        if (semester.id == semesters.selectedId) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = colors.accent)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun SearchResults(search: CatalogueSearch, query: String, actions: CatalogueActions) {
    val state = search.state
    when {
        search.searching && state !is SearchUiState.Results ->
            StudAppLoadingIndicator(title = stringResource(R.string.catalogue_searching))
        state is SearchUiState.Error -> StudAppErrorState(
            title = stringResource(R.string.catalogue_search_error_title),
            message = stringResource(R.string.catalogue_search_error_desc),
            retryLabel = stringResource(R.string.catalogue_retry),
            onRetry = actions.onRetrySearch,
        )
        state is SearchUiState.Results -> CatalogueList {
            items(state.courses, key = { it.id }) { course ->
                CatalogueRow(course = course, onClick = { actions.onOpenCourse(course) })
            }
        }
        state is SearchUiState.Empty -> StudAppEmptyState(
            icon = Icons.Default.Search,
            title = stringResource(R.string.catalogue_empty_title),
            description = stringResource(R.string.catalogue_empty_desc, query),
        )
        // Debounce window before the first request: nothing to say yet.
        else -> StudAppLoadingIndicator(title = stringResource(R.string.catalogue_searching))
    }
}

@Composable
private fun BrowseTree(tree: CatalogueTree, actions: CatalogueActions) {
    Column(Modifier.fillMaxSize()) {
        if (tree.path.isNotEmpty()) {
            Breadcrumb(tree.path, actions.onTreeBack)
            HorizontalDivider(thickness = 0.5.dp, color = studAppColors().separator)
        }
        when {
            tree.loading && tree.nodes.isEmpty() && tree.courses.isEmpty() -> LoadingView()
            tree.error -> StudAppErrorState(
                title = stringResource(R.string.catalogue_search_error_title),
                message = stringResource(R.string.catalogue_tree_error_desc),
                retryLabel = stringResource(R.string.catalogue_retry),
                onRetry = actions.onRetryTree,
            )
            tree.nodes.isEmpty() && tree.courses.isEmpty() -> StudAppEmptyState(
                icon = Icons.Outlined.Folder,
                title = stringResource(R.string.catalogue_tree_empty_title),
                description = stringResource(R.string.catalogue_tree_empty_desc),
            )
            else -> CatalogueList {
                items(tree.nodes, key = { "n-${it.id}" }) { node ->
                    NodeRow(node = node, onClick = { actions.onEnterNode(node) })
                }
                items(tree.courses, key = { "c-${it.id}" }) { course ->
                    CatalogueRow(course = course, onClick = { actions.onOpenCourse(course) })
                }
            }
        }
    }
}

/** "‹ Zurück" pops one level; the path beside it is cut from the front, as on iOS. */
@Composable
private fun Breadcrumb(path: List<CatalogueNode>, onBack: () -> Unit) {
    val colors = studAppColors()
    val backLabel = stringResource(R.string.catalogue_tree_back_a11y)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Row(
            Modifier
                .heightIn(min = HitTarget.minimum)
                .clickable(role = Role.Button, onClick = onBack)
                .semantics(mergeDescendants = true) { contentDescription = backLabel },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(20.dp),
            )
            Text(
                stringResource(R.string.catalogue_tree_back),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = colors.accent,
            )
        }
        Text(
            text = path.joinToString(" › ") { it.name },
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.StartEllipsis,
            // The back button already says where it leads; the path is visual only.
            modifier = Modifier.weight(1f).clearAndSetSemantics {},
        )
    }
}

/** Rows of the tree and of the results, spaced like the iOS stack. */
@Composable
private fun CatalogueList(content: LazyListScope.() -> Unit) {
    val bottom = bottomBarPadding().calculateBottomPadding()
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Spacing.l,
            end = Spacing.l,
            top = Spacing.m,
            bottom = Spacing.m + bottom,
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        content = content,
    )
}

/** The plain grey tile both row kinds sit on (iOS: backgroundSecondary, 12 pt corners, faint hairline). */
private fun Modifier.catalogueTile(colors: StudAppColors, onClickLabel: String, onClick: () -> Unit): Modifier {
    val shape = RoundedCornerShape(12.dp)
    return fillMaxWidth()
        .clip(shape)
        .background(colors.backgroundSecondary)
        .border(0.5.dp, colors.separator.copy(alpha = 0.25f), shape)
        .clickable(onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
}

@Composable
private fun NodeRow(node: CatalogueNode, onClick: () -> Unit) {
    val colors = studAppColors()
    Row(
        Modifier
            .catalogueTile(colors, stringResource(UiR.string.ui_a11y_open_folder), onClick)
            .heightIn(min = HitTarget.minimum)
            .padding(horizontal = Spacing.m, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        // Folder for branches, graduation cap for leaf study-areas, as on iOS.
        Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (node.hasChildren) Icons.Outlined.Folder else Icons.Outlined.School,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            node.name,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = colors.onBackground,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun CatalogueRow(course: Course, onClick: () -> Unit) {
    val colors = studAppColors()
    Column(
        Modifier
            .catalogueTile(colors, stringResource(UiR.string.ui_a11y_open_course), onClick)
            .padding(Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(
            course.displayTitle,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        // Subtitle when present (mirrors iOS). The course number stays
        // omitted by maintainer request.
        course.subtitle?.takeIf { it.isNotBlank() }?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
