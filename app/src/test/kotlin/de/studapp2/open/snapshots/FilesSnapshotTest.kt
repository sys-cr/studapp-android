// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.snapshots

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.Folder
import de.studapp2.open.feature.files.CourseFileGroup
import de.studapp2.open.feature.files.FilePreviewContent
import de.studapp2.open.feature.files.FilesActions
import de.studapp2.open.feature.files.FilesContent
import de.studapp2.open.feature.files.FilesState
import de.studapp2.open.feature.files.FolderActions
import de.studapp2.open.feature.files.FolderContent
import de.studapp2.open.feature.files.FolderState
import de.studapp2.open.feature.files.LevelLoad
import de.studapp2.open.feature.files.PreviewActions
import de.studapp2.open.feature.files.PreviewPhase
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Reference renders of the Files area beyond the tab root. Record with `recordRoborazziDebug`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = RobolectricDeviceQualifiers.Pixel5)
class FilesSnapshotTest {

    @Test
    fun rootCropped() = snapshotMatrix("files_root_cropped") {
        root(
            FilesState(groups = listOf(CourseFileGroup(SnapshotFixtures.courses[1], manyFiles)), semesters = semesters),
        )
    }

    @Test
    fun rootLoading() = snapshotMatrix("files_root_loading") {
        still { root(FilesState(groups = emptyList(), loading = true, semesters = semesters)) }
    }

    @Test
    fun rootEmpty() = snapshotMatrix("files_root_empty") {
        root(FilesState(groups = emptyList(), semesters = semesters))
    }

    @Test
    fun rootError() = snapshotMatrix("files_root_error") {
        root(FilesState(groups = emptyList(), loadError = true))
    }

    @Test
    fun rootSearch() = snapshotMatrix("files_root_search") {
        root(
            FilesState(groups = SnapshotFixtures.courses.map { CourseFileGroup(it, manyFiles) }, semesters = semesters),
            query = "sheet",
        )
    }

    @Test
    fun folder() = snapshotMatrix("files_folder") {
        folder(
            FolderState(title = "Lecture slides", folders = folders, files = SnapshotFixtures.files, canWrite = true),
        )
    }

    @Test
    fun folderUploading() = snapshotMatrix("files_folder_uploading") {
        still {
            folder(
                FolderState(
                    title = "Lecture slides",
                    folders = emptyList(),
                    files = SnapshotFixtures.files,
                    canWrite = true,
                    uploading = true,
                ),
            )
        }
    }

    @Test
    fun folderLoading() = snapshotMatrix("files_folder_loading") {
        still {
            folder(emptyFolder.copy(load = LevelLoad.Loading))
        }
    }

    @Test
    fun folderEmpty() = snapshotMatrix("files_folder_empty") {
        folder(emptyFolder)
    }

    @Test
    fun folderError() = snapshotMatrix("files_folder_error") {
        folder(emptyFolder.copy(load = LevelLoad.Failed))
    }

    @Test
    fun previewLoading() = snapshotMatrix("files_preview_loading") {
        still { preview(PreviewPhase.Loading) }
    }

    @Test
    fun previewReady() = snapshotMatrix("files_preview_ready") {
        preview(PreviewPhase.Ready())
    }

    @Test
    fun previewSaved() = snapshotMatrix("files_preview_saved") {
        preview(PreviewPhase.Ready(noViewer = true), saved = true)
    }

    @Test
    fun previewError() = snapshotMatrix("files_preview_error") {
        preview(PreviewPhase.Failed)
    }

    private val semesters = listOf(SnapshotFixtures.semester)

    private val emptyFolder = FolderState(title = "Algorithms", folders = emptyList(), files = emptyList())

    private val manyFiles: List<FileRef> = (1..6).map { n ->
        SnapshotFixtures.files[0].copy(
            id = "m$n",
            name = if (n % 2 == 0) "Exercise sheet $n.pdf" else "Lecture 0$n.pdf",
            mkdate = SnapshotFixtures.START - n * 3_600L,
        )
    }

    private val folders = listOf(
        folder("d1", "Lecture slides"),
        folder("d2", "Exercises"),
        folder("d3", "Exam archive", readable = false),
    )

    private fun folder(id: String, name: String, readable: Boolean = true) = Folder(
        id = id,
        name = name,
        description = null,
        folderId = null,
        courseId = "c1",
        mkdate = SnapshotFixtures.START,
        chdate = SnapshotFixtures.START,
        orgId = SnapshotFixtures.ORG,
        isReadable = readable,
    )

    @Composable
    private fun still(content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalInspectionMode provides true) { content() }
    }

    @Composable
    private fun root(state: FilesState, query: String = "") {
        FilesContent(
            state = state.copy(selectedSemester = state.semesters.firstOrNull()),
            actions = FilesActions(
                onCourseClick = {},
                onPersonalClick = {},
                onOpenFile = {},
                onSaveFile = {},
                onRetry = {},
                onRefresh = {},
                onSemesterSelect = {},
                onOpenSettings = {},
            ),
            initialQuery = query,
        )
    }

    @Composable
    private fun folder(state: FolderState) {
        FolderContent(
            state = state,
            actions = FolderActions(
                onBack = {},
                onFolderClick = {},
                onOpenFile = {},
                onSaveFile = {},
                onUpload = {},
                onScan = {},
                onRetry = {},
                onRefresh = {},
            ),
        )
    }

    @Composable
    private fun preview(phase: PreviewPhase, saved: Boolean = false) {
        FilePreviewContent(
            file = SnapshotFixtures.files[0],
            phase = phase,
            saved = saved,
            actions = PreviewActions(onClose = {}, onRetry = {}, onOpen = {}, onShare = {}, onSave = {}),
        )
    }
}
