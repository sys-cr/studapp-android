// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.ui.components.StudAppCourseAvatar
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppErrorState
import de.studapp2.open.ui.components.StudAppFileTypeIcon
import de.studapp2.open.ui.components.StudAppHeaderActionMenu
import de.studapp2.open.ui.components.StudAppHelpSheet
import de.studapp2.open.ui.components.StudAppIconTile
import de.studapp2.open.ui.components.StudAppIconTileSource
import de.studapp2.open.ui.components.StudAppMainNavBar
import de.studapp2.open.ui.components.StudAppMenuItem
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppSearchField
import de.studapp2.open.ui.components.WidgetCard
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.components.bottomBarPadding
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import kotlinx.coroutines.flow.Flow
import de.studapp2.open.ui.R as UiR

/** Files tab root – the list of enrolled courses; tap to browse a course's folder tree. */
@Composable
fun FilesScreen(
    viewModel: FilesViewModel,
    onCourseClick: (Course) -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettings: (() -> Unit)? = null,
    onPersonalClick: () -> Unit = {},
) {
    val courses by viewModel.courses.collectAsStateWithLifecycle()
    val loadError by viewModel.loadError.collectAsStateWithLifecycle()
    val semesters by viewModel.semesters.collectAsStateWithLifecycle()
    val selectedSemester by viewModel.selectedSemester.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    // Tapping a file card at the root opens it through the same
    // download-then-view flow the folder browser uses; the trailing button saves.
    val triggerFileDownload = rememberFileDownloader(viewModel, snackbarHostState)

    FilesContent(
        state = FilesState(
            courses = courses,
            loadError = loadError,
            semesters = semesters,
            selectedSemester = selectedSemester,
            refreshing = refreshing,
        ),
        actions = FilesActions(
            onCourseClick = onCourseClick,
            onPersonalClick = onPersonalClick,
            onOpenFile = { triggerFileDownload(it, FileAction.Open) },
            onDownloadFile = { triggerFileDownload(it, FileAction.Save) },
            onRetry = viewModel::retryLoad,
            onRefresh = { viewModel.refreshCourses() },
            onSemesterSelect = { viewModel.switchSemester(it.id) },
            onOpenSettings = onOpenSettings,
            previews = CourseFilePreviews(
                files = viewModel::courseFiles,
                onShown = { viewModel.syncCoursePreview(it) },
            ),
        ),
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}

/** Snapshot of the Files root for [FilesContent]. */
data class FilesState(
    val courses: List<Course>,
    val loadError: Boolean = false,
    val semesters: List<Semester> = emptyList(),
    val selectedSemester: Semester? = null,
    val refreshing: Boolean = false,
)

/** Per-course file preview source for the course blocks. */
data class CourseFilePreviews(
    /** Cached files of one course, shown as a short preview in its block. */
    val files: (courseId: String) -> Flow<List<FileRef>>,
    /** Called once when a course block first appears, to sync its preview. */
    val onShown: (courseId: String) -> Unit,
)

/** Callbacks and per-course file sources for [FilesContent]. */
data class FilesActions(
    val onCourseClick: (Course) -> Unit,
    val onPersonalClick: () -> Unit,
    val onOpenFile: (FileRef) -> Unit,
    val onDownloadFile: (FileRef) -> Unit,
    val onRetry: () -> Unit,
    val onRefresh: () -> Unit,
    val onSemesterSelect: (Semester) -> Unit,
    val onOpenSettings: (() -> Unit)?,
    val previews: CourseFilePreviews,
)

/** Stateless Files root: header menu, semester picker, search and the course blocks. */
@Composable
fun FilesContent(
    state: FilesState,
    actions: FilesActions,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    var query by rememberSaveable { mutableStateOf("") }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    if (showHelp) {
        StudAppHelpSheet(
            title = stringResource(R.string.files_help_title),
            body = stringResource(R.string.files_help_body),
            icon = Icons.Default.Folder,
            onDismiss = { showHelp = false },
        )
    }

    // Aurora confined to the header strip (iOS keeps the body flat); the scroll
    // body reads on the neutral background.
    StudAppPageBackground(modifier = modifier) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                StudAppMainNavBar(
                    title = stringResource(R.string.files_title),
                    trailing = {
                        FilesHeaderMenu(
                            onHelp = { showHelp = true },
                            onOpenSettings = actions.onOpenSettings,
                        )
                    },
                )
                FilesBody(state = state, actions = actions, query = query, onQueryChange = { query = it })
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottomBarInset()),
            )
        }
    }
}

/** Error / empty / searchable course list below the Files header. */
@Composable
private fun FilesBody(
    state: FilesState,
    actions: FilesActions,
    query: String,
    onQueryChange: (String) -> Unit,
) {
    if (state.courses.isEmpty() && state.loadError) {
        StudAppErrorState(
            title = stringResource(R.string.files_error_title),
            message = stringResource(R.string.files_error_message),
            onRetry = actions.onRetry,
        )
    } else if (state.courses.isEmpty()) {
        StudAppEmptyState(
            icon = Icons.Default.FolderOpen,
            title = stringResource(R.string.files_no_courses_title),
            description = stringResource(R.string.files_no_courses_desc),
        )
    } else {
        if (state.semesters.size > 1) {
            FilesSemesterPicker(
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
            modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.xs),
        )
        val q = query.trim()
        val filtered = if (q.isBlank()) {
            state.courses
        } else {
            state.courses.filter { it.displayTitle.contains(q, ignoreCase = true) }
        }
        FilesCourseList(
            filtered = filtered,
            isSearching = q.isNotBlank(),
            refreshing = state.refreshing,
            actions = actions,
        )
    }
}

/** Files-tab header menu: help and – when wired – settings. Scanning lives in a folder. */
@Composable
private fun FilesHeaderMenu(
    onHelp: () -> Unit,
    onOpenSettings: (() -> Unit)?,
) {
    StudAppHeaderActionMenu(
        contentDescription = stringResource(R.string.files_menu),
    ) { dismiss ->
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

/** The course list at the Files root, with pull-to-refresh re-syncing the semester. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilesCourseList(
    filtered: List<Course>,
    isSearching: Boolean,
    refreshing: Boolean,
    actions: FilesActions,
) {
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = actions.onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = bottomBarPadding()) {
            // Personal files ("Meine Dateien") sit above the course list when
            // not searching, mirroring the iOS overview's personal card.
            if (!isSearching) {
                item(key = "personal") { MyFilesRow(onClick = actions.onPersonalClick) }
            }
            items(filtered, key = { it.id }) { course ->
                CourseFilesBlock(
                    course = course,
                    actions = actions,
                    onOpenCourse = { actions.onCourseClick(course) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilesSemesterPicker(
    semesters: List<Semester>,
    selected: Semester?,
    onSelect: (Semester) -> Unit,
) {
    val colors = studAppColors()
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.xs),
    ) {
        Row(
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .padding(vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = selected?.title ?: "", style = MaterialTheme.typography.titleSmall, color = colors.accentOnSoft)
            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = colors.accent)
        }
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            semesters.forEach { sem ->
                DropdownMenuItem(
                    text = { Text(sem.title) },
                    leadingIcon = if (sem.id == selected?.id) {
                        {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                tint = colors.accent,
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        onSelect(sem)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun MyFilesRow(onClick: () -> Unit) {
    val colors = studAppColors()
    val openLabel = stringResource(UiR.string.ui_a11y_open_folder)
    WidgetCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.l, vertical = Spacing.xs)
            .clickable(
                onClickLabel = openLabel,
                role = Role.Button,
                onClick = onClick,
            ),
        contentPadding = PaddingValues(0.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 8dp brand stripe echoes the iOS personal-files card.
            Box(
                modifier = Modifier
                    .width(8.dp)
                    .height(56.dp)
                    .background(colors.accent),
            )
            Spacer(Modifier.size(Spacing.m))
            // Rounded-square accentSoft tile (not a circle), matching iOS StudAppIconTile.
            StudAppIconTile(
                source = StudAppIconTileSource.Vector(Icons.Default.Person),
            )
            Spacer(Modifier.size(Spacing.m))
            Text(
                text = stringResource(R.string.files_my_files),
                style = MaterialTheme.typography.titleSmall,
                color = colors.onBackground,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.8f),
                modifier = Modifier.padding(end = Spacing.m),
            )
        }
    }
}

@Composable
private fun CourseFilesBlock(
    course: Course,
    actions: FilesActions,
    onOpenCourse: () -> Unit,
) {
    val colors = studAppColors()
    val stripe = colors.colorForCourse(course.colorGroup, course.id)
    // Flat all-files-by-course: each visible block collects its course's cached
    // files and syncs a preview on first appearance (mirrors the iOS grouping).
    val files by actions.previews.files(course.id).collectAsStateWithLifecycle(emptyList())
    LaunchedEffect(course.id) { actions.previews.onShown(course.id) }
    val cap = 4
    WidgetCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.xs),
        contentPadding = PaddingValues(0.dp),
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            // Decorative per-course brand stripe – meaning is carried by the title.
            Box(modifier = Modifier.width(4.dp).fillMaxHeight().background(stripe))
            Column(Modifier.padding(vertical = Spacing.s)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                        .clickable(
                            onClickLabel = stringResource(UiR.string.ui_a11y_open),
                            role = Role.Button,
                            onClick = onOpenCourse,
                        )
                        .padding(horizontal = Spacing.m, vertical = Spacing.xs),
                ) {
                    StudAppCourseAvatar(
                        backgroundColor = stripe,
                        monogram = course.displayTitle.take(2),
                    )
                    Spacer(Modifier.size(Spacing.m))
                    Text(
                        text = course.displayTitle,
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
                if (files.isEmpty()) {
                    Text(
                        text = stringResource(R.string.files_preview_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.xs),
                    )
                } else {
                    files.take(cap).forEach { f ->
                        CourseFileRow(
                            file = f,
                            onOpen = { actions.onOpenFile(f) },
                            onDownload = { actions.onDownloadFile(f) },
                        )
                    }
                    if (files.size > cap) {
                        Text(
                            text = pluralStringResource(
                                R.plurals.files_preview_more,
                                files.size - cap,
                                files.size - cap,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accentOnSoft,
                            modifier = Modifier.fillMaxWidth()
                                .clickable(
                                    onClickLabel = stringResource(UiR.string.ui_a11y_open),
                                    role = Role.Button,
                                    onClick = onOpenCourse,
                                )
                                .padding(horizontal = Spacing.m, vertical = Spacing.xs),
                        )
                    }
                }
            }
        }
    }
}

/**
 * A tappable file row inside a [CourseFilesBlock]: type icon + name + size with
 * a trailing download / locked affordance. Plain (no card of its own) since it
 * lives inside the block's WidgetCard.
 */
@Composable
private fun CourseFileRow(
    file: FileRef,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
) {
    val colors = studAppColors()
    val context = LocalContext.current
    val openLabel = stringResource(UiR.string.ui_a11y_open_file)
    val rowModifier = Modifier.fillMaxWidth()
        .then(
            if (file.isDownloadable) {
                Modifier.clickable(
                    onClickLabel = openLabel,
                    role = Role.Button,
                    onClick = onOpen,
                )
            } else {
                Modifier
            },
        )
        .padding(horizontal = Spacing.m, vertical = Spacing.xs)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = rowModifier) {
        StudAppFileTypeIcon(mimeType = file.mimeType ?: "application/octet-stream")
        Spacer(Modifier.size(Spacing.s))
        Column(Modifier.weight(1f)) {
            Text(
                file.name,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                Formatter.formatShortFileSize(context, file.size),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
        if (file.isDownloadable) {
            IconButton(onClick = onDownload) {
                Icon(
                    Icons.Default.FileDownload,
                    contentDescription = stringResource(R.string.files_download, file.name),
                    tint = colors.accent,
                )
            }
        } else {
            Icon(
                Icons.Default.Lock,
                contentDescription = stringResource(R.string.files_not_downloadable),
                tint = colors.onSurfaceVariant.copy(alpha = 0.8f),
                modifier = Modifier.size(18.dp).padding(end = Spacing.s),
            )
        }
    }
}
