// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.core.domain.toCourseSections
import de.studapp2.open.ui.components.LoadingView
import de.studapp2.open.ui.components.StudAppCourseAvatar
import de.studapp2.open.ui.components.StudAppCourseColorSheet
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppErrorState
import de.studapp2.open.ui.components.StudAppSemesterPicker
import de.studapp2.open.ui.components.WidgetCard
import de.studapp2.open.ui.components.bottomBarPadding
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
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val semesters by viewModel.semesters.collectAsStateWithLifecycle()
    val selectedSemester by viewModel.selectedSemester.collectAsStateWithLifecycle()
    var colorCourseId by rememberSaveable { mutableStateOf<String?>(null) }
    MyCoursesContent(
        state = state,
        semesters = semesters,
        selectedSemester = selectedSemester,
        onSemesterSelect = { viewModel.switchSemester(it.id) },
        onRefresh = viewModel::refresh,
        onCourseClick = onCourseClick,
        onChangeColor = { colorCourseId = it.id },
        modifier = modifier,
    )
    val colorCourse = (state as? CoursesUiState.Loaded)?.courses?.firstOrNull { it.id == colorCourseId }
    if (colorCourse != null) {
        StudAppCourseColorSheet(
            courseTitle = colorCourse.displayTitle,
            selected = colorCourse.colorGroup,
            onSelect = { viewModel.setCourseColor(colorCourse.id, it) },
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
) {
    // Local, always-visible search + a soft 5-row crop (matching iOS CoursesView):
    // searching disables the crop so every match is shown.
    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize()) {
        // Show the picker whenever at least one semester resolves (mirrors iOS,
        // which also shows it for a single-semester org).
        if (semesters.isNotEmpty() && selectedSemester != null) {
            StudAppSemesterPicker(
                semesters = semesters,
                selected = selectedSemester,
                onSelect = onSemesterSelect,
            )
        }
        CourseSearchField(query = query, onQueryChange = {
            query = it
            expanded = false
        })
        PullToRefreshBox(
            isRefreshing = state is CoursesUiState.Loading,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            when (state) {
                is CoursesUiState.Loading -> LoadingView()
                is CoursesUiState.Error -> StudAppErrorState(
                    title = stringResource(R.string.courses_error_title),
                    message = stringResource(R.string.courses_error_message),
                    retryLabel = stringResource(R.string.courses_retry),
                    onRetry = onRefresh,
                )
                is CoursesUiState.Loaded -> CoursesLoaded(
                    courses = state.courses,
                    query = query,
                    expanded = expanded,
                    onExpand = { expanded = true },
                    onCourseClick = onCourseClick,
                    onChangeColor = onChangeColor,
                )
            }
        }
    }
}

/** Filters by query (title/subtitle/number, case-insensitive); empty query keeps all. */
private fun filterCourses(courses: List<Course>, query: String): List<Course> {
    if (query.isEmpty()) return courses
    return courses.filter {
        it.displayTitle.contains(query, ignoreCase = true) ||
            it.subtitle?.contains(query, ignoreCase = true) == true ||
            it.number?.contains(query, ignoreCase = true) == true
    }
}

/** Loaded state: empty / no-match / cropped list (5-row soft crop unless searching/expanded). */
@Composable
private fun CoursesLoaded(
    courses: List<Course>,
    query: String,
    expanded: Boolean,
    onExpand: () -> Unit,
    onCourseClick: (Course) -> Unit,
    onChangeColor: (Course) -> Unit,
) {
    val trimmed = query.trim()
    val filtered = filterCourses(courses, trimmed)
    when {
        courses.isEmpty() -> StudAppEmptyState(
            icon = Icons.AutoMirrored.Filled.MenuBook,
            title = stringResource(R.string.courses_empty_title),
            description = stringResource(R.string.courses_empty_desc),
        )
        filtered.isEmpty() -> StudAppEmptyState(
            icon = Icons.AutoMirrored.Filled.MenuBook,
            title = stringResource(R.string.courses_search_empty_title),
            description = stringResource(R.string.courses_search_empty_desc),
        )
        else -> CourseList(filtered, trimmed.isNotEmpty() || expanded, onExpand, onCourseClick, onChangeColor)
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
    showAll: Boolean,
    onExpand: () -> Unit,
    onCourseClick: (Course) -> Unit,
    onChangeColor: (Course) -> Unit,
) {
    val sections = filtered.toCourseSections()
    val ordered = sections.ordered
    val visible = ordered.take(if (showAll) Int.MAX_VALUE else 5)
    val hidden = ordered.size - visible.size
    val visibleCourses = visible.filterNot { it.isStudyGroup }
    val visibleGroups = visible.filter { it.isStudyGroup }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = bottomBarPadding()) {
        if (sections.hasStudyGroups && visibleCourses.isNotEmpty()) {
            item(key = "header-courses") {
                CourseSectionHeader(stringResource(R.string.courses_section_courses))
            }
        }
        items(visibleCourses, key = { it.id }) { course ->
            CourseCard(
                course = course,
                onClick = { onCourseClick(course) },
                onChangeColor = { onChangeColor(course) },
            )
        }
        if (visibleGroups.isNotEmpty()) {
            item(key = "header-study-groups") {
                CourseSectionHeader(stringResource(R.string.courses_section_study_groups))
            }
        }
        items(visibleGroups, key = { it.id }) { course ->
            CourseCard(
                course = course,
                onClick = { onCourseClick(course) },
                onChangeColor = { onChangeColor(course) },
            )
        }
        if (hidden > 0) {
            item(key = "load-more") {
                CourseLoadMoreRow(onClick = onExpand)
            }
        }
    }
}

@Composable
private fun CourseSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = studAppColors().onBackground,
        modifier = Modifier
            .padding(start = Spacing.l, end = Spacing.l, top = Spacing.m, bottom = Spacing.xs)
            .semantics { heading() },
    )
}

@Composable
private fun CourseSearchField(query: String, onQueryChange: (String) -> Unit) {
    val colors = studAppColors()
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        leadingIcon = {
            Icon(
                Icons.Default.Search,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = stringResource(R.string.courses_search_clear),
                        tint = colors.onSurfaceVariant,
                    )
                }
            }
        },
        placeholder = { Text(stringResource(R.string.courses_search_placeholder), color = colors.onSurfaceVariant) },
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.xs),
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
            .padding(vertical = Spacing.m),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.courses_load_more),
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White,
        )
    }
}

@Composable
private fun CourseCard(
    course: Course,
    onClick: () -> Unit,
    onChangeColor: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = studAppColors()
    val courseColor = colors.colorForCourse(course.colorGroup, course.id)
    val openLabel = stringResource(UiR.string.ui_a11y_open_course)
    val changeColorLabel = stringResource(R.string.course_color_menu)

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
                onClick = onClick,
            )
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(changeColorLabel) {
                        onChangeColor()
                        true
                    },
                )
            },
        contentPadding = PaddingValues(Spacing.l),
    ) {
        // Leading 40dp rounded-square monogram avatar (course-color fill),
        // matching the iOS course list row – not a thin color stripe.
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StudAppCourseAvatar(
                backgroundColor = courseColor,
                monogram = course.displayTitle.take(2),
            )
            Spacer(Modifier.width(Spacing.m))
            Column(Modifier.weight(1f)) {
                Text(
                    text = course.displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onBackground,
                )
                course.subtitle?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(Spacing.s))
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.8f),
            )
        }
    }
}
