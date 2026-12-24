// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.text.format.Formatter
import android.webkit.MimeTypeMap
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.courseware.CoursewareFileKind
import de.studapp2.open.core.util.RunningKeys
import kotlinx.coroutines.launch
import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.io.OutputStream

/**
 * Returns a handler that opens a Courseware file the way the files area
 * does: download through the authenticated file route into the session's
 * `cache/files_open` (wiped at sign-out), then hand it to the system viewer
 * or player with `ACTION_VIEW` through the FileProvider. No playback in the
 * app, no autoplay.
 *
 * Audio and video above 150 MB go to the web; from 50 MB on a metered
 * network the person is asked first.
 */
@Composable
internal fun rememberCoursewareFileOpener(
    viewModel: CoursewareViewModel,
    snackbar: SnackbarHostState,
    onOpenWeb: () -> Unit,
): (String, CoursewareFileKind?) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // A second tap neither asks nor downloads again while the first one is on its way.
    val checks = remember { RunningKeys() }
    val downloads = remember { RunningKeys() }
    var pending by remember { mutableStateOf<Pair<FileRef, CoursewareFileKind?>?>(null) }
    val messages = FileMessages(
        loading = stringResource(R.string.courseware_file_loading),
        failed = stringResource(R.string.courseware_file_failed),
        unavailable = stringResource(R.string.courseware_file_unavailable),
        tooLarge = stringResource(R.string.courseware_file_too_large),
        noViewer = stringResource(R.string.courseware_no_viewer),
        openInBrowser = stringResource(R.string.courseware_open_in_browser),
    )

    fun download(file: FileRef, kind: CoursewareFileKind?) {
        scope.launch {
            val outcome = downloads.runOnce(file.id) {
                launch { snackbar.showSnackbar(messages.loading, duration = SnackbarDuration.Short) }
                downloadAndOpen(context, viewModel, file, kind)
            } ?: return@launch
            snackbar.currentSnackbarData?.dismiss()
            snackbar.report(outcome, messages)
        }
    }

    pending?.let { (file, kind) ->
        LargeFileDialog(
            name = file.name,
            size = Formatter.formatShortFileSize(context, file.size),
            onConfirm = {
                pending = null
                download(file, kind)
            },
            onDismiss = { pending = null },
        )
    }

    return { fileId, kind ->
        scope.launch {
            when (val check = checks.runOnce(fileId) { viewModel.checkFile(fileId, kind) }) {
                is CoursewareFileCheck.Ready -> download(check.file, kind)
                is CoursewareFileCheck.Confirm -> pending = check.file to kind
                else -> snackbar.report(check, messages, onOpenWeb)
            }
        }
    }
}

/** Tells what kept a downloaded file from opening; nothing when it opened. */
private suspend fun SnackbarHostState.report(outcome: FileOutcome, messages: FileMessages) {
    when (outcome) {
        FileOutcome.Opened -> Unit
        FileOutcome.NoViewer -> showSnackbar(messages.noViewer, duration = SnackbarDuration.Long)
        FileOutcome.Failed -> showSnackbar(messages.failed, duration = SnackbarDuration.Long)
    }
}

/**
 * Tells why a file did not open; a file too large for the app offers the web.
 * Null stands for a tap while the file was already being checked.
 */
private suspend fun SnackbarHostState.report(
    check: CoursewareFileCheck?,
    messages: FileMessages,
    onOpenWeb: () -> Unit,
) {
    when (check) {
        null -> Unit
        CoursewareFileCheck.TooLarge -> {
            val result = showSnackbar(messages.tooLarge, messages.openInBrowser, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) onOpenWeb()
        }
        CoursewareFileCheck.Unavailable -> showSnackbar(messages.unavailable)
        else -> showSnackbar(messages.failed)
    }
}

@Composable
private fun LargeFileDialog(name: String, size: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.courseware_large_title)) },
        text = { Text(stringResource(R.string.courseware_large_message, name, size)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.courseware_large_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.courseware_large_cancel)) } },
    )
}

private data class FileMessages(
    val loading: String,
    val failed: String,
    val unavailable: String,
    val tooLarge: String,
    val noViewer: String,
    val openInBrowser: String,
)

private enum class FileOutcome { Opened, NoViewer, Failed }

private suspend fun downloadAndOpen(
    context: Context,
    viewModel: CoursewareViewModel,
    file: FileRef,
    kind: CoursewareFileKind?,
): FileOutcome {
    val media = kind == CoursewareFileKind.Audio || kind == CoursewareFileKind.Video
    var target: File? = null
    val ok = viewModel.download(file) { name ->
        val dir = File(context.cacheDir, "$OPEN_DIR/${file.id.replace(UNSAFE_ID, "_")}").apply { mkdirs() }
        val stream = File(dir, name).also { target = it }.outputStream()
        if (media) CappedStream(stream, CoursewareViewModel.MEDIA_LIMIT) else stream
    }
    val downloaded = target
    if (!ok || downloaded == null) {
        downloaded?.delete()
        return FileOutcome.Failed
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", downloaded)
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, mimeTypeFor(downloaded.name))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return runCatching { context.startActivity(intent) }
        .fold(onSuccess = { FileOutcome.Opened }, onFailure = { FileOutcome.NoViewer })
}

/** Fails the transfer once more than [limit] bytes arrive, whatever the metadata said. */
private class CappedStream(out: OutputStream, private val limit: Long) : FilterOutputStream(out) {
    private var written = 0L

    override fun write(b: Int) {
        if (++written > limit) throw IOException("file above limit")
        out.write(b)
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        written += len
        if (written > limit) throw IOException("file above limit")
        out.write(b, off, len)
    }
}

/** MIME type from the file extension; never from the server. */
private fun mimeTypeFor(fileName: String): String {
    val extension = fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "application/octet-stream"
}

/** Whether the active network is metered; unknown counts as metered, so the person is asked. */
fun isActiveNetworkMetered(context: Context): Boolean = runCatching {
    context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: true
}.getOrDefault(true)

/** Same directory as the files area: the copies handed to a viewer, wiped with the session. */
private const val OPEN_DIR = "files_open"
private val UNSAFE_ID = Regex("[^A-Za-z0-9._-]")
