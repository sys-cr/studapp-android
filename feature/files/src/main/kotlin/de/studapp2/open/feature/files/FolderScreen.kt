// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.Folder
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppFileTypeIcon
import de.studapp2.open.ui.components.StudAppIconTile
import de.studapp2.open.ui.components.StudAppIconTileSource
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppSymbol
import de.studapp2.open.ui.components.WidgetCard
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.components.bottomBarPadding
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import de.studapp2.open.ui.R as UiR

/**
 * Browses a single folder level: its subfolders + files. When [folderId] is null
 * this is the course-root level (the course's top folders). Mirrors the iOS
 * FolderTreeView drill-down.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle(initialValue = false)
    val uploadError by viewModel.uploadError.collectAsStateWithLifecycle(initialValue = false)
    val snackbarHostState = remember { SnackbarHostState() }
    val triggerFolderDownload = rememberFileDownloader(viewModel, snackbarHostState)
    if (uploadError) {
        UploadErrorDialog(onDismiss = viewModel::clearUploadError)
    }

    // SAF picker for upload. The blocking read + upload happen in the ViewModel.
    val uploadPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null && folderId != null) {
            viewModel.uploadFromUri(uri, context.contentResolver, folderId, courseId)
        }
    }

    // Scan to folder: pages photographed with the system camera, bound into one PDF
    // or read as text, and fed straight into the existing upload path, mirroring
    // iOS scan-to-folder.
    val capture = rememberDocumentCapture(scope) { scan ->
        if (folderId != null) viewModel.uploadFromUri(scan, context.contentResolver, folderId, courseId)
    }
    DocumentCaptureDialog(capture)

    val folders by remember(courseId, folderId) {
        if (folderId == null) viewModel.rootFolders(courseId) else viewModel.subfolders(folderId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val files by remember(folderId) {
        if (folderId == null) flowOf(emptyList()) else viewModel.files(folderId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    LaunchedEffect(courseId, folderId) {
        if (folderId == null) viewModel.syncCourseRoot(courseId) else viewModel.syncFolder(folderId, courseId)
    }

    StudAppPageBackground(modifier = modifier) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                StudAppBackButton(
                    title = title,
                    contentDescription = stringResource(R.string.files_back),
                    onClick = onBack,
                    modifier = Modifier.padding(horizontal = Spacing.s, vertical = Spacing.xs),
                )
                PullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = { viewModel.refresh(courseId, folderId) },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    FolderContent(
                        folders = folders,
                        files = files,
                        onFolderClick = onFolderClick,
                        onFileAction = triggerFolderDownload,
                    )
                }
            }
            val uploading by viewModel.uploading.collectAsStateWithLifecycle(initialValue = false)
            FolderActionFabs(
                folderId = folderId,
                isWritable = { resolveWritable(viewModel, folderId) },
                isUploading = uploading,
                onUpload = { uploadPicker.launch(arrayOf("*/*")) },
                onScan = capture::start,
            )
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottomBarInset()),
            )
        }
    }
}

/** Server-authority writability of the current folder (false if unknown/root). */
private suspend fun resolveWritable(
    viewModel: FilesViewModel,
    folderId: String?,
): Boolean = folderId?.let { suspendCatching { viewModel.folder(it)?.isWritable }.getOrNull() } ?: false

/** Empty-state-or-list body of a folder level. */
@Composable
private fun FolderContent(
    folders: List<Folder>,
    files: List<FileRef>,
    onFolderClick: (Folder) -> Unit,
    onFileAction: (FileRef, FileAction) -> Unit,
) {
    if (folders.isEmpty() && files.isEmpty()) {
        StudAppEmptyState(
            icon = Icons.Default.Folder,
            title = stringResource(R.string.files_folder_empty_title),
            description = stringResource(R.string.files_folder_empty_desc),
        )
        return
    }
    val context = LocalContext.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = bottomBarPadding()) {
        items(folders, key = { "d-${it.id}" }) { folder ->
            FolderRow(folder = folder, onClick = { onFolderClick(folder) })
        }
        items(files, key = { "f-${it.id}" }) { file ->
            FileRow(
                file = file,
                sizeText = Formatter.formatShortFileSize(context, file.size),
                onAction = { onFileAction(file, it) },
            )
        }
    }
}

/**
 * Action FABs – only inside a folder the server marks writable (server authority,
 * mirrors iOS). A student browsing a read-only course folder sees no
 * write affordance instead of a guaranteed 403. The scan FAB sits above the upload
 * FAB, matching the iOS scan-next-to-upload layout.
 */
@Composable
private fun BoxScope.FolderActionFabs(
    folderId: String?,
    isWritable: suspend () -> Boolean,
    isUploading: Boolean,
    onUpload: () -> Unit,
    onScan: () -> Unit,
) {
    val folderWritable by produceState(false, folderId) { value = isWritable() }
    if (folderId == null || !folderWritable) return
    Column(
        horizontalAlignment = Alignment.End,
        modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = bottomBarInset()).padding(Spacing.l),
    ) {
        SmallFloatingActionButton(onClick = { if (!isUploading) onScan() }) {
            Icon(
                Icons.Default.DocumentScanner,
                contentDescription = stringResource(R.string.files_scan),
            )
        }
        Spacer(Modifier.size(Spacing.s))
        // Disabled while an upload runs (mirrors iOS), so a second pick can't race the
        // first. A spinner replaces the glyph to signal the busy state.
        FloatingActionButton(onClick = { if (!isUploading) onUpload() }) {
            if (isUploading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            } else {
                Icon(Icons.Default.Upload, contentDescription = stringResource(R.string.files_upload))
            }
        }
    }
}

@Composable
private fun UploadErrorDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.files_upload_error_title)) },
        text = { Text(stringResource(R.string.files_upload_error_desc)) },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.files_scan_close))
            }
        },
    )
}

@Composable
private fun FolderRow(folder: Folder, onClick: () -> Unit) {
    val colors = studAppColors()
    // Server authority: a locked folder is not openable – disable the row and show
    // a lock affordance (status never by colour/absence alone). Mirrors iOS.
    val locked = !folder.isReadable
    val openFolderLabel = stringResource(UiR.string.ui_a11y_open_folder)
    val rowModifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.xs)
        .then(
            if (locked) {
                Modifier
            } else {
                Modifier.clickable(
                    onClickLabel = openFolderLabel,
                    role = Role.Button,
                    onClick = onClick,
                )
            },
        )
    WidgetCard(modifier = rowModifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Readable folders get the brand-tinted accentSoft tile (matches iOS);
            // a locked folder keeps a bare dimmed glyph since the muted tint already
            // signals "not interactive".
            if (locked) {
                Icon(
                    Icons.Default.Folder,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant.copy(alpha = 0.8f),
                    modifier = Modifier.size(28.dp),
                )
            } else {
                StudAppIconTile(
                    source = StudAppIconTileSource.StudApp(
                        StudAppSymbol.FolderFull,
                    ),
                )
            }
            Spacer(Modifier.size(Spacing.m))
            Column(Modifier.weight(1f)) {
                Text(
                    folder.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (locked) colors.onSurfaceVariant else colors.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (locked) {
                    Text(
                        stringResource(R.string.files_folder_locked),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            if (locked) {
                // Decorative: the visible "locked" caption above carries the state.
                Icon(
                    Icons.Default.Lock,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant.copy(alpha = 0.8f),
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant.copy(alpha = 0.8f),
                )
            }
        }
    }
}

@Composable
internal fun FileRow(
    file: FileRef,
    sizeText: String,
    onAction: (FileAction) -> Unit,
    // Folder listings show the size only (matching the reference folder rows);
    // the recent-files lists prepend a section-relative "changed" timestamp.
    relativeDate: Boolean = false,
) {
    val colors = studAppColors()
    // Tapping the row opens the file in a viewer (download-then-ACTION_VIEW),
    // mirroring iOS QuickLook preview; the trailing buttons share or save it.
    val openFileLabel = stringResource(UiR.string.ui_a11y_open_file)
    val cardModifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.xs)
        .then(
            if (file.isDownloadable) {
                Modifier.clickable(
                    onClickLabel = openFileLabel,
                    role = Role.Button,
                    onClick = { onAction(FileAction.Open) },
                )
            } else {
                Modifier
            },
        )
    WidgetCard(modifier = cardModifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StudAppFileTypeIcon(mimeType = file.mimeType ?: "application/octet-stream")
            Spacer(Modifier.size(Spacing.m))
            Column(Modifier.weight(1f)) {
                Text(
                    file.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = if (relativeDate) {
                    val relative = DateUtils.getRelativeTimeSpanString(
                        file.chdate * 1000,
                        System.currentTimeMillis(),
                        DateUtils.MINUTE_IN_MILLIS,
                        DateUtils.FORMAT_ABBREV_RELATIVE,
                    )
                    "$relative · $sizeText"
                } else {
                    sizeText
                }
                Text(meta, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            // Share and download affordances – only when the server marks the file
            // downloadable; both download via the authenticated content route.
            // A non-downloadable file shows a lock so its state is never conveyed by
            // the mere absence of a button (status never by absence alone).
            if (file.isDownloadable) {
                IconButton(onClick = { onAction(FileAction.Share) }) {
                    Icon(
                        Icons.Default.Share,
                        contentDescription = stringResource(R.string.files_share, file.name),
                        tint = colors.accent,
                    )
                }
                IconButton(onClick = { onAction(FileAction.Save) }) {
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
}
