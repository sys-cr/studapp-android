// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Cache directory photographed pages and the finished PDF live in. Cleared on
 * sign-out with the other personal caches.
 */
const val SCAN_CACHE_DIR = "scan"

/** Where a page capture stands; drives [DocumentCaptureDialog]. */
internal sealed interface CapturePhase {
    data object Idle : CapturePhase
    data object Capturing : CapturePhase
    data class Review(val pages: Int) : CapturePhase
    data object Recognising : CapturePhase
    data class Recognised(val text: String) : CapturePhase
    data object Writing : CapturePhase
    data object NoCamera : CapturePhase
    data object CameraDenied : CapturePhase
    data object Failed : CapturePhase
    data object RecogniseFailed : CapturePhase
    data object NoText : CapturePhase
}

/**
 * Photographs a document page by page with the system camera and hands it to
 * [onFile] – as one PDF, or as the text read from the pages.
 *
 * Deliberately built from platform parts only – the camera app and Android's own
 * PDF writer. The previous scanner came with a Google library that reports usage
 * diagnostics and an installation identifier to Google; this one sends nothing
 * anywhere. The price is that pages are not cropped or straightened automatically.
 * The text recognition follows the same rule, see [ScanTextRecognizer].
 *
 * The camera may push this app out of memory, so the page list survives recreation
 * through [rememberDocumentCapture]'s saver.
 */
@Stable
internal class DocumentCapture(
    private val context: Context,
    photoPaths: List<String>,
    pendingPath: String?,
    private val uriFor: (File) -> Uri = { file ->
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    },
    private val writePdf: (List<File>, File) -> Boolean = ::writeScanPdf,
    unfinished: CapturePhase? = null,
) {
    private val photos = photoPaths.map(::File).filter { it.exists() }.toMutableList()
    private var pending: File? = pendingPath?.let(::File)
    private val recognizer = ScanTextRecognizer(context)

    /** Hands a target URI to the camera; set by [rememberDocumentCapture]. */
    internal var launchCamera: (Uri) -> Unit = {}

    /** Asks for the camera permission; the answer comes back through [onPermissionResult]. */
    internal var requestCameraPermission: () -> Unit = {}
    internal var scope: CoroutineScope? = null
    internal var onFile: (Uri) -> Unit = {}

    var phase: CapturePhase by mutableStateOf(
        if (pending != null) CapturePhase.Capturing else unfinished ?: reviewOrIdle(),
    )
        private set

    /** Starts a new document, discarding anything left from an earlier one. */
    fun start() {
        scanDir().listFiles()?.forEach { it.delete() }
        photos.clear()
        this.takeNextPage()
    }

    fun takeNextPage() {
        val file = File(scanDir(), "page-${System.nanoTime()}.jpg")
        pending = file
        phase = CapturePhase.Capturing
        // The app declares the camera permission for its QR scanner, and Android
        // then refuses the camera app's intent as long as it is not granted.
        val state = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
        if (state == PackageManager.PERMISSION_GRANTED) openCamera(file) else requestCameraPermission()
    }

    /** The person's answer to the permission request of [takeNextPage]. */
    fun onPermissionResult(granted: Boolean) {
        val file = pending ?: return
        if (granted) openCamera(file) else stopCapturing(CapturePhase.CameraDenied)
    }

    private fun openCamera(file: File) {
        try {
            launchCamera(uriFor(file))
        } catch (_: ActivityNotFoundException) {
            stopCapturing(CapturePhase.NoCamera)
        } catch (_: SecurityException) {
            stopCapturing(CapturePhase.CameraDenied)
        }
    }

    private fun stopCapturing(reason: CapturePhase) {
        pending = null
        phase = reason
    }

    /** Result of the camera: [saved] is false when the user backed out of it. */
    fun onPhotoResult(saved: Boolean) {
        val file = pending
        pending = null
        if (saved && file != null && file.length() > 0) photos += file else file?.delete()
        phase = reviewOrIdle()
    }

    /** Binds the pages into a PDF off the main thread and hands it over. */
    fun finish() {
        val pages = photos.toList()
        val scope = scope ?: return
        phase = CapturePhase.Writing
        scope.launch {
            val pdf = withContext(Dispatchers.IO) {
                val target = File(scanDir(), scanFileName("pdf", System.currentTimeMillis()))
                val written = runCatching { writePdf(pages, target) }.getOrDefault(false)
                if (!written) target.delete()
                target.takeIf { written }
            }
            // Without a PDF the photos are all there is; they stay for another try.
            if (pdf == null) {
                phase = CapturePhase.Failed
                return@launch
            }
            pages.forEach { it.delete() }
            photos.clear()
            phase = CapturePhase.Idle
            onFile(uriFor(pdf))
        }
    }

    /**
     * Reads the text of the photographed pages. The pages are kept: whoever does
     * not like the result goes back and uploads the PDF instead.
     */
    fun recognise() {
        val pages = photos.toList()
        val scope = scope ?: return
        phase = CapturePhase.Recognising
        scope.launch {
            val text = recognizer.recognize(pages)
            phase = when {
                text == null -> CapturePhase.RecogniseFailed
                text.isBlank() -> CapturePhase.NoText
                else -> CapturePhase.Recognised(text)
            }
        }
    }

    /** Reads the pages again when the screen was recreated while they were being read. */
    fun resume() {
        if (phase == CapturePhase.Recognising) recognise()
    }

    /** Writes the recognised [text] as a text file and hands it over. */
    fun uploadText(text: String) {
        val pages = photos.toList()
        val scope = scope ?: return
        phase = CapturePhase.Writing
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                val target = File(scanDir(), scanFileName("txt", System.currentTimeMillis()))
                runCatching { target.writeText(text) }.map { target }.getOrNull()
            }
            if (file == null) {
                phase = CapturePhase.Failed
                return@launch
            }
            pages.forEach { it.delete() }
            photos.clear()
            phase = CapturePhase.Idle
            onFile(uriFor(file))
        }
    }

    /** Throws the photographed pages away. */
    fun discard() {
        photos.forEach { it.delete() }
        photos.clear()
        phase = CapturePhase.Idle
    }

    /** Closes an error notice, or the recognised text, and goes back a step. */
    fun acknowledge() {
        phase = reviewOrIdle()
    }

    private fun reviewOrIdle(): CapturePhase {
        if (photos.isEmpty()) return CapturePhase.Idle
        return CapturePhase.Review(photos.size)
    }

    private fun scanDir(): File = File(context.cacheDir, SCAN_CACHE_DIR).apply { mkdirs() }

    internal fun saveState(): List<String> {
        val reading = phase == CapturePhase.Recognising
        val text = (phase as? CapturePhase.Recognised)?.text.orEmpty()
        return listOf(pending?.path.orEmpty(), if (reading) READING else "", text) + photos.map { it.path }
    }

    companion object {
        fun saver(context: Context) = Saver<DocumentCapture, List<String>>(
            save = { it.saveState() },
            restore = { saved -> restored(context, saved) },
        )

        internal fun restored(context: Context, saved: List<String>): DocumentCapture {
            val (pending, reading, text) = saved
            return DocumentCapture(
                context = context,
                photoPaths = saved.drop(STATE_FIELDS),
                pendingPath = pending.takeIf { it.isNotEmpty() },
                unfinished = when {
                    reading == READING -> CapturePhase.Recognising
                    text.isNotEmpty() -> CapturePhase.Recognised(text)
                    else -> null
                },
            )
        }

        private const val READING = "reading"

        /** What [saveState] lists before the photos. */
        private const val STATE_FIELDS = 3
    }
}

/** Remembers a page capture that hands its finished file to [onFile]. */
@Composable
internal fun rememberDocumentCapture(scope: CoroutineScope, onFile: (Uri) -> Unit): DocumentCapture {
    val context = LocalContext.current.applicationContext
    val capture = rememberSaveable(saver = DocumentCapture.saver(context)) {
        DocumentCapture(context, emptyList(), null)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        capture.onPhotoResult(saved)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // An answer that arrives with a recreated screen comes before the effect below.
        capture.launchCamera = { uri -> camera.launch(uri) }
        capture.onPermissionResult(granted)
    }
    SideEffect {
        capture.launchCamera = { uri -> camera.launch(uri) }
        capture.requestCameraPermission = { permission.launch(Manifest.permission.CAMERA) }
        capture.scope = scope
        capture.onFile = onFile
    }
    LaunchedEffect(capture) { capture.resume() }
    return capture
}

/** The steps between the photographed pages and the uploaded file. */
@Composable
internal fun DocumentCaptureDialog(capture: DocumentCapture) {
    when (val phase = capture.phase) {
        is CapturePhase.Review -> ReviewDialog(capture, phase.pages)
        CapturePhase.Recognising -> WorkingDialog(R.string.files_scan_recognising)
        is CapturePhase.Recognised -> RecognisedDialog(capture, phase.text)
        CapturePhase.Writing -> WorkingDialog(R.string.files_scan_writing)
        CapturePhase.CameraDenied -> CameraDeniedDialog(onDismiss = capture::acknowledge)
        CapturePhase.Idle, CapturePhase.Capturing -> Unit
        else -> FailureStep(capture, phase)
    }
}

@Composable
private fun FailureStep(capture: DocumentCapture, phase: CapturePhase) {
    when (phase) {
        CapturePhase.NoCamera -> FailureDialog(capture, R.string.files_scan_no_camera)
        CapturePhase.Failed -> FailureDialog(capture, R.string.files_scan_failed)
        CapturePhase.RecogniseFailed -> FailureDialog(capture, R.string.files_scan_recognise_failed)
        CapturePhase.NoText -> FailureDialog(capture, R.string.files_scan_no_text)
        else -> Unit
    }
}

/** The step between pages: another page, upload, read the text, or throw away. */
@Composable
private fun ReviewDialog(capture: DocumentCapture, pages: Int) {
    AlertDialog(
        // A stray tap beside the dialog must not throw photographed pages away;
        // only the explicit choice below does.
        onDismissRequest = {},
        title = { Text(pluralStringResource(R.plurals.files_scan_pages_taken, pages, pages)) },
        text = { Text(stringResource(R.string.files_scan_review_body)) },
        // The ways on don't fit one row, and a wrapped row puts them out of order;
        // stacked they read top to bottom in the order they are usually needed.
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = capture::takeNextPage) { Text(stringResource(R.string.files_scan_next_page)) }
                TextButton(onClick = capture::finish) { Text(stringResource(R.string.files_scan_upload_pdf)) }
                TextButton(onClick = capture::recognise) { Text(stringResource(R.string.files_scan_recognise)) }
                TextButton(onClick = capture::discard) { Text(stringResource(R.string.files_scan_discard)) }
            }
        },
    )
}

/** The text read from the pages, to upload as it is or to leave. */
@Composable
private fun RecognisedDialog(capture: DocumentCapture, text: String) {
    AlertDialog(
        onDismissRequest = capture::acknowledge,
        title = { Text(stringResource(R.string.files_scan_text_title)) },
        text = {
            // Long enough to need a scroll, and selectable so a single sentence
            // can be taken out without uploading anything.
            SelectionContainer {
                Text(text, modifier = Modifier.verticalScroll(rememberScrollState()))
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(onClick = { capture.uploadText(text) }) {
                    Text(stringResource(R.string.files_scan_upload_text))
                }
                TextButton(onClick = capture::acknowledge) { Text(stringResource(R.string.files_scan_back)) }
            }
        },
    )
}

/** A step that takes its time: writing the file, or reading the pages. */
@Composable
private fun WorkingDialog(@StringRes title: Int) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(title)) },
        text = { CircularProgressIndicator() },
        confirmButton = {},
    )
}

/** The camera permission is missing; it can be given in the app's system settings. */
@Composable
private fun CameraDeniedDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.files_scan_camera_denied_title)) },
        text = { Text(stringResource(R.string.files_scan_camera_denied)) },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                openAppSettings(context)
            }) { Text(stringResource(R.string.files_scan_camera_settings)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.files_scan_close)) } },
    )
}

/** The app's own page in the system settings, where the camera permission is switched. */
private fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null),
    )
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Something did not work; [message] says what. */
@Composable
private fun FailureDialog(capture: DocumentCapture, @StringRes message: Int) {
    AlertDialog(
        onDismissRequest = capture::acknowledge,
        title = { Text(stringResource(R.string.files_scan_failed_title)) },
        text = { Text(stringResource(message)) },
        confirmButton = {
            TextButton(onClick = capture::acknowledge) { Text(stringResource(R.string.files_scan_close)) }
        },
    )
}
