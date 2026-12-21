// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.ui.theme.StudAppTheme

private val previewSemester = Semester(
    id = "sem-1",
    title = "Summer term 2026",
    token = "SoSe26",
    begin = 1_775_000_000L,
    end = 1_790_000_000L,
    isCurrent = true,
    visible = true,
    orgId = "org-1",
)

private val previewCourses = listOf(
    previewCourse("c1", "Algorithms and Data Structures", "Lecture"),
    previewCourse("c2", "Linear Algebra", "Exercise"),
    previewCourse("c3", "Software Engineering", null),
)

private fun previewCourse(id: String, title: String, subtitle: String?) = Course(
    id = id,
    number = null,
    title = title,
    subtitle = subtitle,
    description = null,
    courseType = null,
    location = null,
    semesterId = previewSemester.id,
    orgId = "org-1",
)

@Composable
private fun MyCoursesPreview(state: CoursesUiState) {
    // StudAppTheme follows the preview uiMode via isSystemInDarkTheme().
    StudAppTheme {
        MyCoursesContent(
            state = state,
            semesters = listOf(previewSemester),
            selectedSemester = previewSemester,
            onSemesterSelect = {},
            onRefresh = {},
            onCourseClick = {},
        )
    }
}

@Preview(name = "Loaded", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large font", showBackground = true, fontScale = 2f)
@Composable
private fun MyCoursesLoadedPreview() {
    MyCoursesPreview(CoursesUiState.Loaded(previewCourses))
}

@Preview(name = "Empty", showBackground = true)
@Composable
private fun MyCoursesEmptyPreview() {
    MyCoursesPreview(CoursesUiState.Loaded(emptyList()))
}

@Preview(name = "Loading", showBackground = true)
@Composable
private fun MyCoursesLoadingPreview() {
    MyCoursesPreview(CoursesUiState.Loading)
}

@Preview(name = "Error", showBackground = true)
@Composable
private fun MyCoursesErrorPreview() {
    MyCoursesPreview(CoursesUiState.Error)
}
