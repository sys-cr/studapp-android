// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Pending
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppErrorState
import de.studapp2.open.ui.components.StudAppHeaderActionMenu
import de.studapp2.open.ui.components.StudAppHelpSheet
import de.studapp2.open.ui.components.StudAppIconTile
import de.studapp2.open.ui.components.StudAppIconTileSource
import de.studapp2.open.ui.components.StudAppLoadingIndicator
import de.studapp2.open.ui.components.StudAppMainNavBar
import de.studapp2.open.ui.components.StudAppMenuItem
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppSearchField
import de.studapp2.open.ui.components.StudAppSemesterPicker
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.components.bottomBarPadding
import de.studapp2.open.ui.files.FileRefSaver
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * Files tab root, as on iOS: every file of the selected semester in one list,
 * grouped by course. A course name opens its folder tree, a file its preview.
 */
@Composable
fun FilesScreen(
    viewModel: FilesViewModel,
    onCourseClick: (Course) -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettings: (() -> Unit)? = null,
    onPersonalClick: () -> Unit = {},
) {
    val courses by viewModel.courses.collectAsStateWithLifecycle()
    val groups by viewModel.courseGroups.collectAsStateWithLifecycle()
    val loading by viewModel.loadingFiles.collectAsStateWithLifecycle()
    val loadError by viewModel.loadError.collectAsStateWithLifecycle()
    val semesters by viewModel.semesters.collectAsStateWithLifecycle()
    val selectedSemester by viewModel.selectedSemester.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val handler = rememberFileHandler(viewModel, snackbarHostState)
    RefreshFailureNotice(viewModel, snackbarHostState)
    var preview by rememberSaveable(stateSaver = FileRefSaver) { mutableStateOf<FileRef?>(null) }

    // The semester's files are fetched once per session, like the iOS semester sync.
    val courseIds = courses.map { it.id }
    LaunchedEffect(courseIds) { viewModel.syncCoursePreviews(courseIds) }
    preview?.let { FilePreviewSheet(file = it, handler = handler, onDismiss = { preview = null }) }

    FilesContent(
        state = FilesState(
            groups = groups,
            loading = loading,
            loadError = loadError,
            semesters = semesters,
            selectedSemester = selectedSemester,
            refreshing = refreshing,
        ),
        actions = FilesActions(
            onCourseClick = onCourseClick,
            onPersonalClick = onPersonalClick,
            onOpenFile = { preview = it },
            onSaveFile = { handler.save(it) },
            onRetry = viewModel::retryLoad,
            onRefresh = viewModel::refreshCourses,
            onSemesterSelect = { viewModel.switchSemester(it.id) },
            onOpenSettings = onOpenSettings,
        ),
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}

/** Says when a pull-to-refresh failed and the list still shows what it had. */
@Composable
internal fun RefreshFailureNotice(viewModel: FilesViewModel, snackbar: SnackbarHostState) {
    val text = stringResource(R.string.files_refresh_failed)
    LaunchedEffect(viewModel, text) { viewModel.refreshFailed.collect { snackbar.showSnackbar(text) } }
}

/** Snapshot of the Files root for [FilesContent]. */
data class FilesState(
    val groups: List<CourseFileGroup>,
    val loading: Boolean = false,
    val loadError: Boolean = false,
    val semesters: List<Semester> = emptyList(),
    val selectedSemester: Semester? = null,
    val refreshing: Boolean = false,
)

/** Callbacks of [FilesContent]. */
data class FilesActions(
    val onCourseClick: (Course) -> Unit,
    val onPersonalClick: () -> Unit,
    val onOpenFile: (FileRef) -> Unit,
    val onSaveFile: (FileRef) -> Unit,
    val onRetry: () -> Unit,
    val onRefresh: () -> Unit,
    val onSemesterSelect: (Semester) -> Unit,
    val onOpenSettings: (() -> Unit)?,
)

/** Stateless Files root: header, semester and search bar, and the course blocks. */
@Composable
fun FilesContent(
    state: FilesState,
    actions: FilesActions,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    initialQuery: String = "",
) {
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    if (showHelp) {
        StudAppHelpSheet(
            title = stringResource(R.string.files_help_title),
            body = stringResource(R.string.files_help_body),
            icon = Icons.Default.Folder,
            onDismiss = { showHelp = false },
        )
    }

    StudAppPageBackground(modifier = modifier) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                StudAppMainNavBar(
                    title = stringResource(R.string.files_title),
                    trailing = {
                        FilesHeaderMenu(onHelp = { showHelp = true }, onOpenSettings = actions.onOpenSettings)
                    },
                )
                FilesSubBar(state = state, actions = actions, query = query, onQueryChange = { query = it })
                FilesBody(state = state, actions = actions, query = query)
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottomBarInset()),
            )
        }
    }
}

/** The strip below the header: the semester pill, the search field and a hairline. */
@Composable
private fun FilesSubBar(
    state: FilesState,
    actions: FilesActions,
    query: String,
    onQueryChange: (String) -> Unit,
) {
    Column(Modifier.padding(top = Spacing.m - Spacing.xs, bottom = Spacing.s + 2.dp - Spacing.xs)) {
        if (state.semesters.isNotEmpty() && state.selectedSemester != null) {
            StudAppSemesterPicker(
                semesters = state.semesters,
                selected = state.selectedSemester,
                onSelect = actions.onSemesterSelect,
            )
        }
        StudAppSearchField(
            text = query,
            onTextChange = onQueryChange,
            placeholder = stringResource(R.string.files_search_placeholder),
            clearContentDescription = stringResource(R.string.files_search_clear),
            shape = CircleShape,
            modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.xs),
        )
    }
    Spacer(Modifier.fillMaxWidth().height(0.5.dp).background(studAppColors().separator))
}

/** Loading, or the scrolling list with the personal card and the course blocks. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilesBody(state: FilesState, actions: FilesActions, query: String) {
    when {
        state.groups.isEmpty() && state.loading -> StudAppLoadingIndicator(
            title = stringResource(R.string.files_loading),
            contentDescription = stringResource(R.string.files_loading_a11y),
        )
        else -> PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = actions.onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            FilesList(state = state, groups = filterCourseFiles(state.groups, query), actions = actions)
        }
    }
}

@Composable
private fun FilesList(state: FilesState, groups: List<CourseFileGroup>, actions: FilesActions) {
    // Blocks the person opened with "Load more"; they stay open while the tab lives.
    var expanded by rememberSaveable { mutableStateOf(emptySet<String>()) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = bottomBarPadding(PaddingValues(Spacing.l)),
    ) {
        item(key = "personal") { PersonalFilesCard(onClick = actions.onPersonalClick) }
        groups.forEach { group ->
            courseBlock(
                group = group,
                expanded = group.course.id in expanded,
                onExpand = { expanded = expanded + group.course.id },
                actions = actions,
            )
        }
        if (groups.isEmpty()) {
            item(key = "empty") {
                NoFiles(
                    hasFiles = state.groups.isNotEmpty(),
                    loadError = state.loadError,
                    onRetry = actions.onRetry,
                    modifier = Modifier.fillParentMaxHeight(EMPTY_STATE_HEIGHT),
                )
            }
        }
    }
}

/** Why no file is listed: the search found none, they could not be loaded, or there are none. */
@Composable
private fun NoFiles(hasFiles: Boolean, loadError: Boolean, onRetry: () -> Unit, modifier: Modifier) {
    when {
        hasFiles -> StudAppEmptyState(
            icon = Icons.Outlined.SearchOff,
            title = stringResource(R.string.files_search_empty_title),
            description = stringResource(R.string.files_search_empty_desc),
            modifier = modifier,
        )
        loadError -> StudAppErrorState(
            title = stringResource(R.string.files_error_title),
            message = stringResource(R.string.files_error_message),
            retryLabel = stringResource(R.string.files_error_retry),
            onRetry = onRetry,
            modifier = modifier,
        )
        else -> StudAppEmptyState(
            icon = Icons.Outlined.Inbox,
            title = stringResource(R.string.files_root_empty_title),
            description = stringResource(R.string.files_root_empty_desc),
            modifier = modifier,
        )
    }
}

/** One course: its tappable title, the first few file cards and "Load more". */
private fun LazyListScope.courseBlock(
    group: CourseFileGroup,
    expanded: Boolean,
    onExpand: () -> Unit,
    actions: FilesActions,
) {
    val course = group.course
    val visible = if (expanded) group.files else group.files.take(INITIAL_FILES_PER_GROUP)
    item(key = "h-${course.id}") {
        CourseHeader(title = course.displayTitle, onClick = { actions.onCourseClick(course) })
    }
    items(visible, key = { "f-${course.id}-${it.id}" }) { file ->
        val stripe = studAppColors().colorForCourse(course.colorGroup, course.id)
        FileCard(
            file = file,
            stripe = stripe,
            showDate = true,
            onOpen = { actions.onOpenFile(file) },
            onSave = { actions.onSaveFile(file) },
            modifier = Modifier.padding(bottom = CardGap),
        )
    }
    if (visible.size < group.files.size) {
        item(key = "m-${course.id}") { ExpandRow(onClick = onExpand) }
    }
}

/** Block heading: the course title and a chevron, opening the course's folders. */
@Composable
private fun CourseHeader(title: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.l - CardGap)
            .heightIn(min = HitTarget.minimum)
            .clickable(
                onClickLabel = stringResource(R.string.files_open_course),
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        FilesSectionHeader(title, Modifier.weight(1f))
        RowChevron(Modifier.size(16.dp))
    }
}

/** "Load more" below a cropped block: brand fill, white text, opens the block in place. */
@Composable
private fun ExpandRow(onClick: () -> Unit) {
    val colors = studAppColors()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        modifier = Modifier
            .padding(bottom = CardGap)
            .fillMaxWidth()
            .heightIn(min = HitTarget.minimum)
            .background(colors.accent, RoundedCornerShape(Radius.listRow))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.m, vertical = Spacing.s + 2.dp),
    ) {
        Icon(Icons.Outlined.Pending, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        Text(
            stringResource(R.string.files_expand_more),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
        )
    }
}

/** The "My files" card on top: brand stripe, person tile, title and subtitle. */
@Composable
private fun PersonalFilesCard(onClick: () -> Unit) {
    val colors = studAppColors()
    FilesCard(
        Modifier
            .padding(bottom = CardGap)
            .clickable(
                onClickLabel = stringResource(R.string.files_open_personal),
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(FileCardStripe).fillMaxHeight().background(colors.accent))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.m),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = HitTarget.minimum)
                    .padding(Spacing.m),
            ) {
                StudAppIconTile(source = StudAppIconTileSource.Vector(Icons.Default.AccountCircle))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                    Text(
                        stringResource(R.string.files_my_files),
                        style = rowTitleStyle(),
                        fontWeight = FontWeight.Medium,
                        color = colors.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(R.string.files_my_files_subtitle),
                        style = footnoteStyle(),
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                RowChevron()
            }
        }
    }
}

/** Files-tab header menu: help and, when wired, settings. Scanning lives in a folder. */
@Composable
private fun FilesHeaderMenu(onHelp: () -> Unit, onOpenSettings: (() -> Unit)?) {
    StudAppHeaderActionMenu(contentDescription = stringResource(R.string.files_menu)) { dismiss ->
        StudAppMenuItem(
            icon = Icons.Default.HelpOutline,
            text = stringResource(R.string.files_help),
            onClick = {
                dismiss()
                onHelp()
            },
        )
        if (onOpenSettings != null) {
            StudAppMenuItem(
                icon = Icons.Default.Settings,
                text = stringResource(R.string.files_settings),
                onClick = {
                    dismiss()
                    onOpenSettings()
                },
            )
        }
    }
}

/** Files shown per course block before "Load more", as on iOS. */
internal const val INITIAL_FILES_PER_GROUP = 4

/** Share of the list's height the empty state below the personal card takes. */
private const val EMPTY_STATE_HEIGHT = 0.7f
