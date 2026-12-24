// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import android.Manifest
import android.content.ClipData
import android.content.ContentResolver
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
import java.io.OutputStream

/**
 * What the Files screens do with a file, through the app's own hardened client.
 *
 * [fetch] downloads a file into app-private cache for the preview, from where
 * [view] hands it to a viewer and [share] to the app picked in the system share
 * sheet, both through the FileProvider. [save] keeps a copy in the public
 * Downloads collection; it runs in the view model's scope so it survives leaving
 * the screen, and reports progress and the result as a system notification (the
 * permission is asked for on the first save) and in the snackbar while the
 * screen is open. The MIME type comes from the file extension, never from the server.
 */
internal class FileHandler(
    private val context: Context,
    private val viewModel: FilesViewModel,
    private val requestSave: (FileRef, (Boolean) -> Unit) -> Unit,
    private val shareTitle: String,
) {
    /** Downloads [file] into app-private cache; null when that failed. */
    suspend fun fetch(file: FileRef): File? {
        viewModel.recordFileOpen(file.id)
        var target: File? = null
        val ok = viewModel.download(file) { name ->
            val dir = File(context.cacheDir, "$FILES_OPEN_CACHE_DIR/${file.id.replace(UNSAFE_ID, "_")}")
                .apply { mkdirs() }
            File(dir, name).also { target = it }.outputStream()
        }
        return target.takeIf { ok }
    }

    /** Opens [local] in a viewer app; false when no app can show it. */
    fun view(local: File): Boolean {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uriFor(local), mimeTypeFor(local.name))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /** Offers [local] in the system share sheet. */
    fun share(local: File) {
        runCatching { context.startActivity(shareChooserIntent(uriFor(local), mimeTypeFor(local.name), shareTitle)) }
    }

    /** Saves [file] to Downloads; [onResult] learns whether that worked. */
    fun save(file: FileRef, onResult: (Boolean) -> Unit = {}) = requestSave(file, onResult)

    private fun uriFor(local: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", local)
}

/** The [FileHandler] of a Files screen; save outcomes show in [snackbar]. */
@Composable
internal fun rememberFileHandler(viewModel: FilesViewModel, snackbar: SnackbarHostState): FileHandler {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val scope = rememberCoroutineScope()
    val notifier = remember(appContext) { DownloadNotifier(appContext) }
    var pendingSave by remember { mutableStateOf<Pair<FileRef, (Boolean) -> Unit>?>(null) }
    val saved = stringResource(R.string.files_download_saved)
    val failed = stringResource(R.string.files_download_failed)
    val retry = stringResource(R.string.files_download_retry)
    val shareTitle = stringResource(R.string.files_share_chooser)

    fun save(file: FileRef, onResult: (Boolean) -> Unit) {
        viewModel.viewModelScope.launch {
            // A second tap while the file is being saved starts nothing.
            val ok = viewModel.runningSaves.runOnce(file.id) {
                saveWithNotification(appContext, viewModel, notifier, file)
            } ?: return@launch
            onResult(ok)
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                if (ok) {
                    snackbar.showSnackbar(saved)
                } else {
                    val result = snackbar.showSnackbar(failed, actionLabel = retry, duration = SnackbarDuration.Long)
                    if (result == SnackbarResult.ActionPerformed) save(file, onResult)
                }
            }
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // Saved either way; without the permission the snackbar is the only feedback.
        pendingSave?.let { (file, onResult) -> save(file, onResult) }
        pendingSave = null
    }

    return remember(context, viewModel, shareTitle) {
        FileHandler(
            context = context,
            viewModel = viewModel,
            requestSave = { file, onResult ->
                if (hasNotificationPermission(context)) {
                    save(file, onResult)
                } else {
                    pendingSave = file to onResult
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            shareTitle = shareTitle,
        )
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
): Boolean {
    notifier.started(file.id, file.name)
    val saved = try {
        saveToDownloads(context, viewModel, file)
    } catch (cancelled: CancellationException) {
        notifier.cancel(file.id)
        throw cancelled
    }
    return if (saved != null) {
        notifier.saved(file.id, file.name, saved.uri, saved.mimeType)
        true
    } else {
        notifier.failed(file.id, file.name)
        false
    }
}

/** A file stored in the public Downloads collection. */
private data class SavedFile(val uri: Uri, val mimeType: String)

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

/** Creates the Downloads entry a file is written to; other apps see it once it is complete. */
private fun insertPendingDownload(resolver: ContentResolver, name: String, mimeType: String): Uri {
    val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, name)
        put(MediaStore.Downloads.MIME_TYPE, mimeType)
        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        put(MediaStore.Downloads.IS_PENDING, 1)
    }
    return resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        ?: throw IOException("Downloads entry not created")
}

private suspend fun saveToDownloads(context: Context, viewModel: FilesViewModel, file: FileRef): SavedFile? {
    val resolver = context.contentResolver
    var item: Uri? = null
    var mimeType = GENERIC_MIME
    val sink: (String) -> OutputStream = { name ->
        mimeType = mimeTypeFor(name)
        val uri = insertPendingDownload(resolver, name, mimeType)
        item = uri
        resolver.openOutputStream(uri) ?: throw IOException("Downloads entry not writable")
    }
    val ok = try {
        viewModel.download(file, sink)
    } catch (cancelled: CancellationException) {
        item?.let { uri -> runCatching { resolver.delete(uri, null, null) } }
        throw cancelled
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
