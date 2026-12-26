// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.Folder
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.ui.components.RefreshFailedNotice
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppErrorState
import de.studapp2.open.ui.components.StudAppHeaderActionMenu
import de.studapp2.open.ui.components.StudAppLoadingIndicator
import de.studapp2.open.ui.components.StudAppMainNavBar
import de.studapp2.open.ui.components.StudAppMenuItem
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.components.bottomBarPadding
import de.studapp2.open.ui.files.FileRefSaver
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import kotlinx.coroutines.flow.flowOf

/**
 * One folder level, as iOS `FolderTreeView`: its subfolders and files as cards
 * under "Folders" and "Files". When [folderId] is null this is the course's (or
 * the personal area's) top level. Upload and scan sit in the header menu of a
 * folder the server lets the person write to.
 */
@Composable
fun FolderScreen(
    viewModel: FilesViewModel,
    courseId: String,
    folderId: String?,
    title: String,
    onFolderClick: (Folder) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val uploading by viewModel.uploading.collectAsStateWithLifecycle()
    val uploadError by viewModel.uploadError.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val handler = rememberFileHandler(viewModel, snackbarHostState)
    RefreshFailedNotice(viewModel.refreshFailed)
    var preview by rememberSaveable(stateSaver = FileRefSaver) { mutableStateOf<FileRef?>(null) }
    if (uploadError) UploadErrorDialog(onDismiss = viewModel::clearUploadError)
    preview?.let { FilePreviewSheet(file = it, handler = handler, onDismiss = { preview = null }) }

    // SAF picker for upload. The blocking read + upload happen in the ViewModel.
    val uploadPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && folderId != null) viewModel.uploadFromUri(uri, context.contentResolver, folderId, courseId)
    }
    // Scan to folder: pages photographed with the system camera, bound into one PDF
    // or read as text, and fed straight into the upload path, as on iOS.
    val capture = rememberDocumentCapture(scope) { scan ->
        if (folderId != null) viewModel.uploadScan(scan, context.contentResolver, folderId, courseId)
    }
    DocumentCaptureDialog(capture)

    val folders by remember(courseId, folderId) {
        if (folderId == null) viewModel.rootFolders(courseId) else viewModel.subfolders(folderId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val files by remember(folderId) {
        if (folderId == null) flowOf(emptyList()) else viewModel.files(folderId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val writable by rememberWritable(viewModel, folderId)
    var attempt by remember { mutableIntStateOf(0) }
    val load = rememberLevelLoad(viewModel, courseId, folderId, attempt)

    Box(modifier.fillMaxSize()) {
        FolderContent(
            state = FolderState(
                title = title,
                folders = folders,
                files = files,
                load = load,
                canWrite = writable,
                uploading = uploading,
                refreshing = refreshing,
            ),
            actions = FolderActions(
                onBack = onBack,
                onFolderClick = onFolderClick,
                onOpenFile = { preview = it },
                onSaveFile = { handler.save(it) },
                onUpload = { uploadPicker.launch(arrayOf("*/*")) },
                onScan = capture::start,
                onRetry = { attempt++ },
                onRefresh = { viewModel.refresh(courseId, folderId) },
            ),
        )
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottomBarInset()),
        )
    }
}

/** Server authority: only a folder the server marks writable offers upload and scan. */
@Composable
private fun rememberWritable(viewModel: FilesViewModel, folderId: String?) = produceState(false, folderId) {
    value = folderId?.let { suspendCatching { viewModel.folder(it)?.isWritable }.getOrNull() } ?: false
}

/** Fetches the level from the server, again on each new [attempt], and tells how that stands. */
@Composable
private fun rememberLevelLoad(viewModel: FilesViewModel, courseId: String, folderId: String?, attempt: Int): LevelLoad {
    var load by remember(courseId, folderId) { mutableStateOf(LevelLoad.Loading) }
    LaunchedEffect(courseId, folderId, attempt) {
        load = LevelLoad.Loading
        load = if (viewModel.syncLevel(courseId, folderId)) LevelLoad.Done else LevelLoad.Failed
    }
    return load
}

/** Where the server fetch of a folder level stands. */
enum class LevelLoad { Loading, Done, Failed }

/** Snapshot of one folder level for [FolderContent]. */
data class FolderState(
    val title: String,
    val folders: List<Folder>,
    val files: List<FileRef>,
    val load: LevelLoad = LevelLoad.Done,
    val canWrite: Boolean = false,
    val uploading: Boolean = false,
    val refreshing: Boolean = false,
)

/** Callbacks of [FolderContent]. */
data class FolderActions(
    val onBack: () -> Unit,
    val onFolderClick: (Folder) -> Unit,
    val onOpenFile: (FileRef) -> Unit,
    val onSaveFile: (FileRef) -> Unit,
    val onUpload: () -> Unit,
    val onScan: () -> Unit,
    val onRetry: () -> Unit,
    val onRefresh: () -> Unit,
)

/** Stateless folder level: header with back and actions, then loading, error, empty or the cards. */
@Composable
fun FolderContent(state: FolderState, actions: FolderActions, modifier: Modifier = Modifier) {
    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            StudAppMainNavBar(
                title = state.title,
                titleWeight = FontWeight.Normal,
                leading = {
                    StudAppBackButton(
                        title = stringResource(R.string.files_back),
                        contentDescription = stringResource(R.string.files_back),
                        onClick = actions.onBack,
                    )
                },
                trailing = if (state.canWrite) {
                    { FolderMenu(uploading = state.uploading, onUpload = actions.onUpload, onScan = actions.onScan) }
                } else {
                    null
                },
            )
            if (state.uploading) UploadProgress()
            FolderBody(state, actions)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolderBody(state: FolderState, actions: FolderActions) {
    val empty = state.folders.isEmpty() && state.files.isEmpty()
    when {
        empty && state.load == LevelLoad.Loading -> StudAppLoadingIndicator(
            title = stringResource(R.string.files_loading),
            contentDescription = stringResource(R.string.files_loading_a11y),
        )
        empty && state.load == LevelLoad.Failed -> StudAppErrorState(
            title = stringResource(R.string.files_error_title),
            message = stringResource(R.string.files_error_message),
            retryLabel = stringResource(R.string.files_error_retry),
            onRetry = actions.onRetry,
        )
        else -> PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = actions.onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            if (empty) {
                StudAppEmptyState(
                    icon = Icons.Outlined.FolderOpen,
                    title = stringResource(R.string.files_folder_empty_title),
                    description = stringResource(R.string.files_folder_empty_desc),
                )
            } else {
                FolderCards(state.folders, state.files, actions)
            }
        }
    }
}

/** The "Folders" and "Files" sections, each a heading over its cards. */
@Composable
private fun FolderCards(folders: List<Folder>, files: List<FileRef>, actions: FolderActions) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = bottomBarPadding(PaddingValues(Spacing.l))) {
        if (folders.isNotEmpty()) {
            item(key = "h-folders") { SectionHeading(R.string.files_section_folders) }
            items(folders, key = { "d-${it.id}" }) { folder ->
                FolderCard(
                    folder = folder,
                    onClick = { actions.onFolderClick(folder) },
                    modifier = Modifier.padding(top = CardGap),
                )
            }
        }
        if (folders.isNotEmpty() && files.isNotEmpty()) {
            item(key = "gap") { Spacer(Modifier.height(Spacing.l)) }
        }
        if (files.isNotEmpty()) {
            item(key = "h-files") { SectionHeading(R.string.files_section_files) }
            items(files, key = { "f-${it.id}" }) { file ->
                FileCard(
                    file = file,
                    onOpen = { actions.onOpenFile(file) },
                    onSave = { actions.onSaveFile(file) },
                    modifier = Modifier.padding(top = CardGap),
                )
            }
        }
    }
}

@Composable
private fun SectionHeading(text: Int) {
    FilesSectionHeader(stringResource(text), Modifier.fillMaxWidth())
}

/** Header menu of a writable folder: upload (off while one runs) and scan, as on iOS. */
@Composable
private fun FolderMenu(uploading: Boolean, onUpload: () -> Unit, onScan: () -> Unit) {
    StudAppHeaderActionMenu(contentDescription = stringResource(R.string.files_folder_menu)) { dismiss ->
        StudAppMenuItem(
            icon = Icons.Outlined.AddCircleOutline,
            text = stringResource(R.string.files_upload),
            enabled = !uploading,
            onClick = {
                dismiss()
                onUpload()
            },
        )
        StudAppMenuItem(
            icon = Icons.Default.DocumentScanner,
            text = stringResource(R.string.files_scan),
            onClick = {
                dismiss()
                onScan()
            },
        )
    }
}

/** Thin bar under the header while an upload runs. */
@Composable
private fun UploadProgress() {
    val colors = studAppColors()
    val label = stringResource(R.string.files_uploading)
    val modifier = Modifier.fillMaxWidth().semantics { contentDescription = label }
    if (LocalInspectionMode.current) {
        LinearProgressIndicator(progress = { STILL_PROGRESS }, modifier = modifier, color = colors.accent)
    } else {
        LinearProgressIndicator(modifier = modifier, color = colors.accent)
    }
}

@Composable
private fun UploadErrorDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.files_upload_error_title)) },
        text = { Text(stringResource(R.string.files_upload_error_desc)) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.files_upload_error_ok)) }
        },
    )
}
