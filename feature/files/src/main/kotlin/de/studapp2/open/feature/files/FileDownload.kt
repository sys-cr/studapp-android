// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import android.Manifest
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.domain.FileRef
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

/** How a download ended, so the caller can pick the matching snackbar. */
private enum class DownloadOutcome { HandedOver, Saved, NoViewer, Failed }

/**
 * Returns a handler that downloads a file through the app's own hardened client.
 * [FileAction.Open] and [FileAction.Share] store it in app-private cache and hand
 * it to a viewer, or to the app picked in the system share sheet, through the
 * FileProvider; [FileAction.Save] saves it to the public Downloads collection.
 * Every action downloads afresh, so a share always carries the current version.
 * Saving runs in the view model's scope so it survives leaving the screen, and
 * reports progress and the result as a system notification (the permission is
 * asked for on the first save). The MIME type comes from the file extension,
 * never from the server. The snackbar mirrors the outcome while the screen is open.
 */
@Composable
internal fun rememberFileDownloader(
    viewModel: FilesViewModel,
    snackbar: SnackbarHostState,
): (file: FileRef, action: FileAction) -> Unit {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val notifier = remember(appContext) { DownloadNotifier(appContext) }
    var pendingSave by remember { mutableStateOf<FileRef?>(null) }
    val messages = DownloadMessages(
        loading = stringResource(R.string.files_download_loading),
        saved = stringResource(R.string.files_download_saved),
        noViewer = stringResource(R.string.files_open_no_app),
        failed = stringResource(R.string.files_download_failed),
        retry = stringResource(R.string.files_download_retry),
    )
    val shareTitle = stringResource(R.string.files_share_chooser)

    fun report(outcome: DownloadOutcome, retry: () -> Unit) {
        scope.launch { snackbar.showOutcome(outcome, messages, retry) }
    }

    fun open(file: FileRef) {
        viewModel.recordFileOpen(file.id)
        scope.launch {
            launch { snackbar.showSnackbar(messages.loading, duration = SnackbarDuration.Short) }
            report(downloadAndHandOver(context, viewModel, file, shareTitle = null)) { open(file) }
        }
    }

    fun share(file: FileRef) {
        scope.launch {
            launch { snackbar.showSnackbar(messages.loading, duration = SnackbarDuration.Short) }
            report(downloadAndHandOver(context, viewModel, file, shareTitle)) { share(file) }
        }
    }

    fun save(file: FileRef) {
        scope.launch { snackbar.showSnackbar(messages.loading, duration = SnackbarDuration.Short) }
        viewModel.viewModelScope.launch {
            report(saveWithNotification(appContext, viewModel, notifier, file)) { save(file) }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // Saved either way; without the permission the snackbar is the only feedback.
        pendingSave?.let(::save)
        pendingSave = null
    }

    return { file, action ->
        when {
            action == FileAction.Open -> open(file)
            action == FileAction.Share -> share(file)
            hasNotificationPermission(context) -> save(file)
            else -> {
                pendingSave = file
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

/** Mirrors [outcome] in the snackbar; a failure offers [retry]. */
private suspend fun SnackbarHostState.showOutcome(
    outcome: DownloadOutcome,
    messages: DownloadMessages,
    retry: () -> Unit,
) {
    currentSnackbarData?.dismiss()
    when (outcome) {
        DownloadOutcome.HandedOver -> Unit
        DownloadOutcome.Saved -> showSnackbar(messages.saved)
        DownloadOutcome.NoViewer -> showSnackbar(messages.noViewer, duration = SnackbarDuration.Long)
        DownloadOutcome.Failed -> {
            val result = showSnackbar(
                message = messages.failed,
                actionLabel = messages.retry,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) retry()
        }
    }
}

private fun hasNotificationPermission(context: Context): Boolean {
    val state = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
    return state == PackageManager.PERMISSION_GRANTED
}

/** Saves [file] to Downloads while [notifier] shows progress and the result. */
private suspend fun saveWithNotification(
    context: Context,
    viewModel: FilesViewModel,
    notifier: DownloadNotifier,
    file: FileRef,
): DownloadOutcome {
    notifier.started(file.id, file.name)
    val saved = try {
        saveToDownloads(context, viewModel, file)
    } catch (cancelled: CancellationException) {
        notifier.cancel(file.id)
        throw cancelled
    }
    return if (saved != null) {
        notifier.saved(file.id, file.name, saved.uri, saved.mimeType)
        DownloadOutcome.Saved
    } else {
        notifier.failed(file.id, file.name)
        DownloadOutcome.Failed
    }
}

/** A file stored in the public Downloads collection. */
private data class SavedFile(val uri: Uri, val mimeType: String)

private data class DownloadMessages(
    val loading: String,
    val saved: String,
    val noViewer: String,
    val failed: String,
    val retry: String,
)

/**
 * Downloads [file] into app-private cache and hands it on: to a viewer, or with
 * a [shareTitle] to the system share sheet.
 */
private suspend fun downloadAndHandOver(
    context: Context,
    viewModel: FilesViewModel,
    file: FileRef,
    shareTitle: String?,
): DownloadOutcome {
    var target: File? = null
    val ok = viewModel.download(file) { name ->
        val dir = File(context.cacheDir, "$FILES_OPEN_CACHE_DIR/${file.id.replace(UNSAFE_ID, "_")}").apply { mkdirs() }
        File(dir, name).also { target = it }.outputStream()
    }
    val downloaded = target
    if (!ok || downloaded == null) return DownloadOutcome.Failed
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", downloaded)
    val mimeType = mimeTypeFor(downloaded.name)
    val intent = if (shareTitle != null) {
        shareChooserIntent(uri, mimeType, shareTitle)
    } else {
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mimeType)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return runCatching { context.startActivity(intent) }
        .fold(onSuccess = { DownloadOutcome.HandedOver }, onFailure = { DownloadOutcome.NoViewer })
}

/**
 * The system share sheet for one file behind a FileProvider [uri]. The stream
 * also travels as [ClipData], so the read grant reaches the app picked in the
 * sheet and covers nothing else.
 */
internal fun shareChooserIntent(uri: Uri, mimeType: String, title: String): Intent {
    val send = Intent(Intent.ACTION_SEND)
        .setType(mimeType)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    return Intent.createChooser(send, title)
}

private suspend fun saveToDownloads(context: Context, viewModel: FilesViewModel, file: FileRef): SavedFile? {
    val resolver = context.contentResolver
    var item: Uri? = null
    var mimeType = GENERIC_MIME
    val ok = viewModel.download(file) { name ->
        mimeType = mimeTypeFor(name)
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Downloads entry not created")
        item = uri
        resolver.openOutputStream(uri) ?: throw IOException("Downloads entry not writable")
    }
    val uri = item ?: return null
    val finished = runCatching {
        if (ok) {
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } else {
            resolver.delete(uri, null, null)
        }
    }.isSuccess
    return if (ok && finished) SavedFile(uri, mimeType) else null
}

/** MIME type from the file extension; unknown extensions stay generic. */
private fun mimeTypeFor(fileName: String): String {
    val extension = fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: GENERIC_MIME
}

/**
 * Cache directory holding files copied out for an external viewer.
 *
 * Public because it is personal content that has to go when the session does:
 * the teardown deletes it by name, and a rename here that the teardown does not
 * follow would silently leave a user's course files on the device.
 */
const val FILES_OPEN_CACHE_DIR = "files_open"
private const val GENERIC_MIME = "application/octet-stream"
private val UNSAFE_ID = Regex("[^A-Za-z0-9._-]")
