// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.catalogue

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.Course
import de.studapp2.open.feature.catalogue.R
import de.studapp2.open.ui.components.LoadingView
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppErrorState
import de.studapp2.open.ui.components.StudAppSearchField
import de.studapp2.open.ui.components.WidgetCard
import de.studapp2.open.ui.components.bottomBarPadding
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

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
    val isSearch = query.trim().length >= 3

    // Load the browse tree the first time we render it (outside a search).
    LaunchedEffect(isSearch) { if (!isSearch) viewModel.ensureTreeLoaded() }

    Column(modifier.fillMaxSize()) {
        SemesterPicker(viewModel)
        StudAppSearchField(
            text = query,
            onTextChange = viewModel::setQuery,
            placeholder = stringResource(R.string.catalogue_search_placeholder),
            clearContentDescription = stringResource(R.string.catalogue_search_clear),
            modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s),
        )
        if (isSearch) {
            SearchResults(viewModel, onOpenCourse)
        } else {
            BrowseTree(viewModel, onOpenCourse)
        }
    }
}

/**
 * Menu-style semester picker driving both search and browse. A menu (not a
 * segmented control) because the semester count grows over time and would blow
 * past the 320 dp mobile floor as segments. Mirrors the iOS catalogue picker.
 */
@Composable
private fun SemesterPicker(viewModel: CatalogueViewModel) {
    val semesters by viewModel.semesters.collectAsStateWithLifecycle()
    val selectedId by viewModel.selectedSemesterId.collectAsStateWithLifecycle()
    val selectedTitle by viewModel.selectedSemesterTitle.collectAsStateWithLifecycle()
    if (semesters.isEmpty()) return
    val colors = studAppColors()
    var expanded by remember { mutableStateOf(false) }
    val a11yLabel = stringResource(R.string.catalogue_semester_a11y)

    Surface(
        color = colors.backgroundSecondary,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .padding(horizontal = Spacing.l, vertical = Spacing.s)
            .fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .clickable(
                    onClickLabel = a11yLabel,
                    role = Role.Button,
                ) { expanded = true }
                .heightIn(min = 48.dp)
                .padding(horizontal = Spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.CalendarMonth,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(Spacing.s))
            Text(
                text = selectedTitle ?: stringResource(R.string.catalogue_semester_fallback),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onBackground,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.Default.UnfoldMore,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            semesters.forEach { semester ->
                DropdownMenuItem(
                    text = { Text(semester.title) },
                    onClick = {
                        expanded = false
                        viewModel.selectSemester(semester.id)
                    },
                    leadingIcon = {
                        if (semester.id == selectedId) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = colors.accent)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun SearchResults(viewModel: CatalogueViewModel, onOpenCourse: (Course) -> Unit) {
    val state by viewModel.searchState.collectAsStateWithLifecycle()
    val searching by viewModel.searching.collectAsStateWithLifecycle()
    when {
        searching && state !is CatalogueViewModel.SearchUiState.Results -> LoadingView()
        state is CatalogueViewModel.SearchUiState.Error -> StudAppErrorState(
            title = stringResource(R.string.catalogue_search_error_title),
            message = stringResource(R.string.catalogue_search_error_desc),
            retryLabel = stringResource(R.string.catalogue_retry),
            onRetry = viewModel::retrySearch,
        )
        state is CatalogueViewModel.SearchUiState.Results -> {
            val results = (state as CatalogueViewModel.SearchUiState.Results).courses
            LazyColumn(Modifier.fillMaxSize(), contentPadding = bottomBarPadding()) {
                items(results, key = { it.id }) { course ->
                    CatalogueRow(course = course, onClick = { onOpenCourse(course) })
                }
            }
        }
        else -> StudAppEmptyState(
            icon = Icons.AutoMirrored.Filled.MenuBook,
            title = stringResource(R.string.catalogue_empty_title),
            description = stringResource(R.string.catalogue_empty_desc),
        )
    }
}

@Composable
private fun BrowseTree(viewModel: CatalogueViewModel, onOpenCourse: (Course) -> Unit) {
    val nodes by viewModel.nodes.collectAsStateWithLifecycle()
    val courses by viewModel.nodeCourses.collectAsStateWithLifecycle()
    val path by viewModel.path.collectAsStateWithLifecycle()
    val loading by viewModel.treeLoading.collectAsStateWithLifecycle()
    val error by viewModel.treeError.collectAsStateWithLifecycle()
    val colors = studAppColors()

    if (loading && nodes.isEmpty() && courses.isEmpty()) {
        LoadingView()
        return
    }
    if (error) {
        StudAppErrorState(
            title = stringResource(R.string.catalogue_tree_error_title),
            message = stringResource(R.string.catalogue_tree_error_desc),
            retryLabel = stringResource(R.string.catalogue_retry),
            onRetry = viewModel::retryTree,
        )
        return
    }
    if (nodes.isEmpty() && courses.isEmpty()) {
        StudAppEmptyState(
            icon = Icons.AutoMirrored.Filled.MenuBook,
            title = stringResource(R.string.catalogue_tree_empty_title),
            description = stringResource(R.string.catalogue_tree_empty_desc),
        )
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = bottomBarPadding()) {
        if (path.isNotEmpty()) {
            item(key = "crumb") {
                // Tappable breadcrumb: a leading back chevron pops one level
                // (mirrors the iOS tree browser "Back" affordance).
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { viewModel.treeBack() }
                        .padding(horizontal = Spacing.l, vertical = Spacing.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.catalogue_tree_back),
                        tint = colors.accent,
                    )
                    Text(
                        text = path.joinToString(" › ") { it.name },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(start = Spacing.xs),
                    )
                }
            }
        }
        items(nodes, key = { "n-${it.id}" }) { node ->
            val openFolderLabel = stringResource(UiR.string.ui_a11y_open_folder)
            WidgetCard(
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = Spacing.l, vertical = Spacing.xs)
                    .clickable(
                        onClickLabel = openFolderLabel,
                        role = Role.Button,
                    ) { viewModel.enterNode(node) },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Folder for branches, graduation cap for leaf study-areas
                    // (a node-type cue matching the iOS folder/graduationcap split).
                    Icon(
                        imageVector = if (node.hasChildren) Icons.Default.Folder else Icons.Default.School,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(Spacing.s))
                    Text(
                        node.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onBackground,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant.copy(alpha = 0.8f),
                    )
                }
            }
        }
        items(courses, key = { "c-${it.id}" }) { course ->
            CatalogueRow(course = course, onClick = { onOpenCourse(course) })
        }
    }
}

@Composable
private fun CatalogueRow(course: Course, onClick: () -> Unit) {
    val colors = studAppColors()
    val openLabel = stringResource(UiR.string.ui_a11y_open_course)
    WidgetCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.l, vertical = Spacing.xs)
            .clickable(
                onClickLabel = openLabel,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    course.displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                // Subtitle when present (mirrors iOS). The course number stays
                // omitted by maintainer request.
                course.subtitle?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.8f),
            )
        }
    }
}
