// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.core.domain.toCourseSections
import de.studapp2.open.ui.components.RefreshFailedNotice
import de.studapp2.open.ui.components.StudAppCourseAvatar
import de.studapp2.open.ui.components.StudAppCourseColorSheet
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppErrorState
import de.studapp2.open.ui.components.StudAppLoadingIndicator
import de.studapp2.open.ui.components.StudAppSearchField
import de.studapp2.open.ui.components.StudAppSemesterPicker
import de.studapp2.open.ui.components.WidgetCard
import de.studapp2.open.ui.components.bottomBarPadding
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

/** "Meine Veranstaltungen" content (semester picker + course list), reusable inside the Courses tab chrome. */
@Composable
fun MyCoursesContent(
    viewModel: CoursesViewModel,
    onCourseClick: (Course) -> Unit,
    modifier: Modifier = Modifier,
    /** Stands above the courses and scrolls with them; gone while searching. */
    header: (@Composable () -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val semesters by viewModel.semesters.collectAsStateWithLifecycle()
    val selectedSemester by viewModel.selectedSemester.collectAsStateWithLifecycle()
    val lecturerNames by viewModel.lecturerNames.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    RefreshFailedNotice(viewModel.refreshFailed)
    var colorCourseId by rememberSaveable { mutableStateOf<String?>(null) }
    MyCoursesContent(
        state = state,
        semesters = semesters,
        selectedSemester = selectedSemester,
        onSemesterSelect = { viewModel.switchSemester(it.id) },
        onRefresh = viewModel::refresh,
        onCourseClick = onCourseClick,
        onChangeColor = { colorCourseId = it.id },
        lecturerNames = lecturerNames,
        onSearch = viewModel::searchLecturers,
        refreshing = refreshing,
        header = header,
        modifier = modifier,
    )
    val colorCourse = (state as? CoursesUiState.Loaded)?.courses?.firstOrNull { it.id == colorCourseId }
    if (colorCourse != null) {
        StudAppCourseColorSheet(
            courseTitle = colorCourse.displayTitle,
            selected = colorCourse.colorGroup,
            // Like iOS, picking a tone closes the sheet; the tone it already has
            // closes it without writing.
            onSelect = {
                if (it != colorCourse.colorGroup) viewModel.setCourseColor(colorCourse.id, it)
                colorCourseId = null
            },
            onDismiss = { colorCourseId = null },
        )
    }
}

/** Stateless "Meine Veranstaltungen" content, driven entirely by its parameters. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyCoursesContent(
    state: CoursesUiState,
    semesters: List<Semester>,
    selectedSemester: Semester?,
    onSemesterSelect: (Semester) -> Unit,
    onRefresh: () -> Unit,
    onCourseClick: (Course) -> Unit,
    modifier: Modifier = Modifier,
    /** Long press on a course: pick its colour. */
    onChangeColor: (Course) -> Unit = {},
    /** Search text the list starts with (previews and snapshots). */
    initialQuery: String = "",
    /** Lecturer names known so far; the search matches them too. */
    lecturerNames: CourseLecturerNames = CourseLecturerNames(),
    /** Tells which text is searched in which courses. */
    onSearch: (String, List<Course>) -> Unit = { _, _ -> },
    /** A refresh runs; the list stays up meanwhile. */
    refreshing: Boolean = false,
    /** Stands above the courses and scrolls with them; gone while searching. */
    header: (@Composable () -> Unit)? = null,
) {
    // Local, always-visible search + a soft 5-row crop (matching iOS CoursesView):
    // searching disables the crop so every match is shown.
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val semesterTitles = remember(semesters) { semesters.associate { it.id to it.title } }
    val courses = (state as? CoursesUiState.Loaded)?.courses.orEmpty()
    LaunchedEffect(query, courses) { onSearch(query, courses) }
    Column(modifier.fillMaxSize()) {
        // Sub bar as on iOS: picker pill over the always-visible search
        // capsule, closed by a hairline.
        Column(Modifier.fillMaxWidth().padding(top = Spacing.s, bottom = Spacing.s + 2.dp)) {
            // Show the picker whenever at least one semester resolves (mirrors iOS,
            // which also shows it for a single-semester org).
            if (semesters.isNotEmpty() && selectedSemester != null) {
                StudAppSemesterPicker(
                    semesters = semesters,
                    selected = selectedSemester,
                    onSelect = onSemesterSelect,
                )
            }
            StudAppSearchField(
                text = query,
                onTextChange = {
                    query = it
                    expanded = false
                },
                placeholder = stringResource(R.string.courses_search_placeholder),
                clearContentDescription = stringResource(R.string.courses_search_clear),
                shape = CircleShape,
                modifier = Modifier.padding(start = Spacing.l, end = Spacing.l, top = Spacing.xs),
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = studAppColors().separator)
        PullToRefreshBox(
            isRefreshing = refreshing || state is CoursesUiState.Loading,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            when (state) {
                is CoursesUiState.Loading -> StudAppLoadingIndicator(title = stringResource(R.string.courses_loading))
                is CoursesUiState.Error -> StudAppErrorState(
                    title = stringResource(R.string.courses_error_title),
                    message = stringResource(R.string.courses_error_message),
                    retryLabel = stringResource(R.string.courses_retry),
                    onRetry = onRefresh,
                )
                is CoursesUiState.Loaded -> CoursesLoaded(
                    courses = state.courses,
                    query = query,
                    semesterTitles = semesterTitles,
                    lecturerNames = lecturerNames,
                    expanded = expanded,
                    header = header.takeIf { query.isBlank() },
                    actions = CourseListActions(
                        onExpand = { expanded = true },
                        onReload = onRefresh,
                        onCourseClick = onCourseClick,
                        onChangeColor = onChangeColor,
                    ),
                )
            }
        }
    }
}

/** What a row of the course list can lead to. */
private class CourseListActions(
    val onExpand: () -> Unit,
    val onReload: () -> Unit,
    val onCourseClick: (Course) -> Unit,
    val onChangeColor: (Course) -> Unit,
)

/**
 * Filters by query (title, course number, semester and the lecturers known in
 * [lecturers], case-insensitive); an empty query keeps all.
 */
internal fun filterCourses(
    courses: List<Course>,
    query: String,
    semesterTitles: Map<String, String>,
    lecturers: Map<String, List<String>> = emptyMap(),
): List<Course> {
    if (query.isEmpty()) return courses
    return courses.filter {
        it.displayTitle.contains(query, ignoreCase = true) ||
            it.number?.contains(query, ignoreCase = true) == true ||
            semesterTitles[it.semesterId]?.contains(query, ignoreCase = true) == true ||
            lecturers[it.id].orEmpty().any { name -> name.contains(query, ignoreCase = true) }
    }
}

/** Loaded state: empty / no-match / cropped list (5-row soft crop unless searching/expanded). */
@Composable
private fun CoursesLoaded(
    courses: List<Course>,
    query: String,
    semesterTitles: Map<String, String>,
    lecturerNames: CourseLecturerNames,
    expanded: Boolean,
    header: (@Composable () -> Unit)?,
    actions: CourseListActions,
) {
    val trimmed = query.trim()
    val filtered = filterCourses(courses, trimmed, semesterTitles, lecturerNames.byCourse)
    when {
        courses.isEmpty() -> StudAppEmptyState(
            icon = Icons.Default.School,
            title = stringResource(R.string.courses_empty_title),
            description = stringResource(R.string.courses_empty_desc),
            actionLabel = stringResource(R.string.courses_empty_reload),
            onAction = actions.onReload,
        )
        filtered.isEmpty() && lecturerNames.isLoading ->
            StudAppLoadingIndicator(title = stringResource(R.string.courses_searching_lecturers))
        filtered.isEmpty() -> StudAppEmptyState(
            icon = Icons.Default.Search,
            title = stringResource(R.string.courses_search_empty_title),
            description = stringResource(R.string.courses_search_empty_desc),
        )
        else -> CourseList(filtered, semesterTitles, trimmed.isNotEmpty() || expanded, header, actions)
    }
}

/**
 * Regular courses first, study groups after them. Section headers only appear
 * once the list holds a study group; a list of regular courses alone keeps its
 * header-less look. The soft crop applies to the combined order.
 */
@Composable
private fun CourseList(
    filtered: List<Course>,
    semesterTitles: Map<String, String>,
    showAll: Boolean,
    header: (@Composable () -> Unit)?,
    actions: CourseListActions,
) {
    val sections = filtered.toCourseSections()
    val ordered = sections.ordered
    val visible = ordered.take(if (showAll) Int.MAX_VALUE else 5)
    val hidden = ordered.size - visible.size
    val visibleCourses = visible.filterNot { it.isStudyGroup }
    val visibleGroups = visible.filter { it.isStudyGroup }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = Spacing.xs, bottom = bottomBarPadding().calculateBottomPadding()),
    ) {
        if (header != null) item(key = "header") { header() }
        if (sections.hasStudyGroups && visibleCourses.isNotEmpty()) {
            item(key = "header-courses") {
                CourseSectionHeader(stringResource(R.string.courses_section_courses))
            }
        }
        items(visibleCourses, key = { it.id }) { course ->
            CourseCard(course, semesterTitles[course.semesterId], actions)
        }
        if (visibleGroups.isNotEmpty()) {
            item(key = "header-study-groups") {
                CourseSectionHeader(stringResource(R.string.courses_section_study_groups))
            }
        }
        items(visibleGroups, key = { it.id }) { course ->
            CourseCard(course, semesterTitles[course.semesterId], actions)
        }
        if (hidden > 0) {
            item(key = "load-more") {
                CourseLoadMoreRow(onClick = actions.onExpand)
            }
        }
    }
}

@Composable
private fun CourseSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = studAppColors().onSurfaceVariant,
        modifier = Modifier
            .padding(start = Spacing.l, end = Spacing.l, top = Spacing.m, bottom = Spacing.xs)
            .semantics { heading() },
    )
}

@Composable
private fun CourseLoadMoreRow(onClick: () -> Unit) {
    val colors = studAppColors()
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.l, vertical = Spacing.s)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.accent)
            .clickable(onClick = onClick, role = Role.Button)
            .heightIn(min = HitTarget.minimum)
            .padding(vertical = Spacing.m, horizontal = Spacing.l),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.MoreHoriz,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier
                .size(18.dp)
                .border(1.5.dp, Color.White, CircleShape)
                .padding(1.dp),
        )
        Text(
            text = stringResource(R.string.courses_load_more),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
        )
    }
}

/**
 * One course as on iOS: avatar (the course's picture or its monogram), title (up to two lines) over the
 * semester, chevron. Long press picks the colour.
 */
@Composable
private fun CourseCard(
    course: Course,
    semesterTitle: String?,
    actions: CourseListActions,
    modifier: Modifier = Modifier,
) {
    val colors = studAppColors()
    val courseColor = colors.colorForCourse(course.colorGroup, course.id)
    val openLabel = stringResource(UiR.string.ui_a11y_open_course)
    val changeColorLabel = stringResource(R.string.course_color_menu)
    val onChangeColor = { actions.onChangeColor(course) }

    WidgetCard(
        cornerRadius = Radius.listRow,
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.l, vertical = Spacing.xs)
            .combinedClickable(
                onClickLabel = openLabel,
                role = Role.Button,
                onLongClickLabel = changeColorLabel,
                onLongClick = onChangeColor,
                onClick = { actions.onCourseClick(course) },
            )
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(changeColorLabel) {
                        onChangeColor()
                        true
                    },
                )
            },
        contentPadding = PaddingValues(horizontal = Spacing.l, vertical = Spacing.m),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StudAppCourseAvatar(
                backgroundColor = courseColor,
                monogram = courseMonogram(course.displayTitle),
                // The course's own picture where it set one; the monogram otherwise.
                imageUrl = course.avatarUrl,
            )
            Spacer(Modifier.width(Spacing.m))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(
                    text = course.displayTitle,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = colors.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                semesterTitle?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(Spacing.s))
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
