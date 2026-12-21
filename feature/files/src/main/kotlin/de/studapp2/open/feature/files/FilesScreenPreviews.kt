// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.ui.theme.StudAppTheme
import kotlinx.coroutines.flow.flowOf

private val previewSemesters = listOf(
    previewSemester("sem-1", "Summer term 2026", isCurrent = true),
    previewSemester("sem-0", "Winter term 2025/26", isCurrent = false),
)

private val previewCourses = listOf(
    previewCourse("c1", "Algorithms and Data Structures"),
    previewCourse("c2", "Linear Algebra"),
)

private val previewFiles = listOf(
    previewFile("f1", "Lecture 01.pdf", "application/pdf", downloadable = true),
    previewFile("f2", "Exercise sheet.docx", null, downloadable = false),
)

private fun previewSemester(id: String, title: String, isCurrent: Boolean) = Semester(
    id = id,
    title = title,
    token = id,
    begin = 0L,
    end = 0L,
    isCurrent = isCurrent,
    visible = true,
    orgId = "org-1",
)

private fun previewCourse(id: String, title: String) = Course(
    id = id,
    number = null,
    title = title,
    subtitle = null,
    description = null,
    courseType = null,
    location = null,
    semesterId = "sem-1",
    orgId = "org-1",
)

private fun previewFile(id: String, name: String, mimeType: String?, downloadable: Boolean) = FileRef(
    id = id,
    name = name,
    description = null,
    mimeType = mimeType,
    size = 245_000L,
    mkdate = 0L,
    chdate = 0L,
    folderId = "folder-1",
    courseId = "c1",
    downloadUrl = null,
    isDownloadable = downloadable,
    orgId = "org-1",
)

private val previewActions = FilesActions(
    onCourseClick = {},
    onPersonalClick = {},
    onOpenFile = {},
    onDownloadFile = {},
    onRetry = {},
    onRefresh = {},
    onSemesterSelect = {},
    onOpenSettings = {},
    previews = CourseFilePreviews(files = { flowOf(previewFiles) }, onShown = {}),
)

@Composable
private fun FilesPreview(state: FilesState) {
    StudAppTheme {
        FilesContent(state = state, actions = previewActions)
    }
}

@Preview(name = "Loaded", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large font", showBackground = true, fontScale = 2f)
@Composable
private fun FilesLoadedPreview() {
    FilesPreview(
        FilesState(
            courses = previewCourses,
            semesters = previewSemesters,
            selectedSemester = previewSemesters.first(),
        ),
    )
}

@Preview(name = "Refreshing", showBackground = true)
@Composable
private fun FilesRefreshingPreview() {
    FilesPreview(FilesState(courses = previewCourses, refreshing = true))
}

@Preview(name = "Empty", showBackground = true)
@Composable
private fun FilesEmptyPreview() {
    FilesPreview(FilesState(courses = emptyList()))
}

@Preview(name = "Error", showBackground = true)
@Composable
private fun FilesErrorPreview() {
    FilesPreview(FilesState(courses = emptyList(), loadError = true))
}
