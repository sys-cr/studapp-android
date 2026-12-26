// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import android.content.Context
import android.net.ConnectivityManager
import android.text.format.Formatter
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.courseware.CoursewareFileKind
import de.studapp2.open.core.util.RunningKeys
import de.studapp2.open.ui.files.FileRefSaver
import de.studapp2.open.ui.files.fetchForViewing
import de.studapp2.open.ui.files.viewFile
import kotlinx.coroutines.launch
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
    var pending by rememberSaveable(stateSaver = FileRefSaver) { mutableStateOf<FileRef?>(null) }
    var pendingKind by rememberSaveable { mutableStateOf<CoursewareFileKind?>(null) }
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

    pending?.let { file ->
        LargeFileDialog(
            name = file.name,
            size = Formatter.formatShortFileSize(context, file.size),
            onConfirm = {
                pending = null
                download(file, pendingKind)
            },
            onDismiss = { pending = null },
        )
    }

    return { fileId, kind ->
        scope.launch {
            when (val check = checks.runOnce(fileId) { viewModel.checkFile(fileId, kind) }) {
                is CoursewareFileCheck.Ready -> download(check.file, kind)
                is CoursewareFileCheck.Confirm -> {
                    pending = check.file
                    pendingKind = kind
                }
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
    val downloaded = context.fetchForViewing(file.id) { openSink ->
        viewModel.download(file) { name ->
            if (media) CappedStream(openSink(name), CoursewareViewModel.MEDIA_LIMIT) else openSink(name)
        }
    } ?: return FileOutcome.Failed
    return if (context.viewFile(downloaded)) FileOutcome.Opened else FileOutcome.NoViewer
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

/** Whether the active network is metered; unknown counts as metered, so the person is asked. */
fun isActiveNetworkMetered(context: Context): Boolean = runCatching {
    context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: true
}.getOrDefault(true)
