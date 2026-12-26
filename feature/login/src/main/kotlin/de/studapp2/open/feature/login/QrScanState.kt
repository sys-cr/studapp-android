// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.login

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.studapp2.open.ui.components.StudAppMainNavBar
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import kotlinx.coroutines.delay
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Where the scan flow stands: the camera permission is asked for only when the user taps "Scan". */
private enum class ScanStage { Idle, Explain, Denied, Scanning }

/**
 * The "Scan QR code" action of the connect screen: explains the camera use,
 * asks for the permission (only now, never earlier), then shows the camera.
 * [onScanned] gets each QR code found and returns whether it was a Stud.IP
 * connect code; anything else is refused on screen and scanning goes on.
 * Without the permission the address entry stays fully usable.
 */
@Composable
internal fun rememberQrScan(onScanned: (String) -> Boolean): QrScanState {
    val context = LocalContext.current
    var stage by rememberSaveable { mutableStateOf(ScanStage.Idle) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        stage = if (granted) ScanStage.Scanning else ScanStage.Denied
    }
    val state = remember {
        QrScanState(available = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY))
    }
    state.start = {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        stage = if (granted) ScanStage.Scanning else ScanStage.Explain
    }
    state.content = {
        when (stage) {
            ScanStage.Idle -> Unit
            ScanStage.Explain -> CameraExplanationDialog(
                onContinue = { permission.launch(Manifest.permission.CAMERA) },
                onDismiss = { stage = ScanStage.Idle },
            )
            ScanStage.Denied -> CameraDeniedDialog(onDismiss = { stage = ScanStage.Idle })
            ScanStage.Scanning -> QrScannerView(
                onScanned = { text -> onScanned(text).also { if (it) stage = ScanStage.Idle } },
                onClose = { stage = ScanStage.Idle },
            )
        }
    }
    return state
}

/**
 * Handle to the scan flow: [start] on tap, [content] drawn over the connect screen.
 * [available] is false on devices without any camera; the scan action is hidden there.
 */
internal class QrScanState(val available: Boolean) {
    var start: () -> Unit = {}
    var content: @Composable () -> Unit = {}
}

/** Before the system asks: what the camera is used for, and that the address works without it. */
@Composable
fun CameraExplanationDialog(onContinue: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.connect_camera_title)) },
        text = { Text(stringResource(R.string.connect_camera_explanation)) },
        confirmButton = { TextButton(onClick = onContinue) { Text(stringResource(R.string.connect_continue)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.connect_cancel)) } },
        containerColor = studAppColors().backgroundSecondary,
    )
}

/** After a refusal: the address still works, or the permission can be given in the app's system settings. */
@Composable
fun CameraDeniedDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.connect_camera_denied_title)) },
        text = { Text(stringResource(R.string.connect_camera_denied)) },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                openAppSettings(context)
            }) { Text(stringResource(R.string.connect_camera_settings)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.connect_ok)) } },
        // Neutral like the iOS alerts, not the tinted Material surface.
        containerColor = studAppColors().backgroundSecondary,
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

/**
 * Shows and analyses the back camera where there is one; tablets and
 * Chromebooks may only have a front camera. False without any.
 */
private fun ProcessCameraProvider.bindFirstCamera(
    owner: LifecycleOwner,
    preview: Preview,
    analysis: ImageAnalysis,
): Boolean {
    unbindAll()
    val camera = listOf(CameraSelector.DEFAULT_BACK_CAMERA, CameraSelector.DEFAULT_FRONT_CAMERA)
        .firstOrNull { runCatching { hasCamera(it) }.getOrDefault(false) } ?: return false
    bindToLifecycle(owner, camera, preview, analysis)
    return true
}

/** Full-screen camera preview that decodes every frame until a Stud.IP code is found. */
@Composable
private fun QrScannerView(onScanned: (String) -> Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnScanned by rememberUpdatedState(onScanned)
    var refused by remember { mutableStateOf(false) }
    var cameraMissing by remember { mutableStateOf(false) }
    val previewView = remember { PreviewView(context) }
    val cameraLabel = stringResource(R.string.connect_camera_preview)

    DisposableEffect(lifecycleOwner) {
        val executor = Executors.newSingleThreadExecutor()
        val done = AtomicBoolean(false)
        val analysis = qrAnalysis(executor) { text ->
            ContextCompat.getMainExecutor(context).execute {
                if (!done.get()) {
                    if (currentOnScanned(text)) done.set(true) else refused = true
                }
            }
        }
        val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            // The camera may be blocked by the device's policy or fail to start.
            val bound = runCatching { providerFuture.get().bindFirstCamera(lifecycleOwner, preview, analysis) }
            cameraMissing = !bound.getOrDefault(false)
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            done.set(true)
            analysis.clearAnalyzer()
            if (providerFuture.isDone) runCatching { providerFuture.get().unbindAll() }
            executor.shutdown()
        }
    }
    LaunchedEffect(refused) {
        if (refused) {
            delay(REFUSED_HINT_MS)
            refused = false
        }
    }

    BackHandler(onBack = onClose)
    QrScannerLayout(refused = refused, cameraMissing = cameraMissing, onClose = onClose) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize().semantics { contentDescription = cameraLabel },
        )
    }
}

/**
 * The scanner around the camera picture; also what the snapshot tests render.
 * [refused]: the last code was not a Stud.IP code. [cameraMissing]: no camera
 * could be opened; said in place of [camera].
 */
@Composable
fun QrScannerLayout(
    refused: Boolean,
    cameraMissing: Boolean,
    onClose: () -> Unit,
    camera: @Composable () -> Unit = {},
) {
    ScannerFrame(onClose = onClose) {
        if (cameraMissing) {
            Text(
                text = stringResource(R.string.connect_camera_unavailable),
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).padding(Spacing.xl),
            )
        } else {
            camera()
        }
        val hint = if (refused) R.string.connect_camera_foreign_code else R.string.connect_camera_hint
        Text(
            text = stringResource(hint),
            style = MaterialTheme.typography.bodySmall,
            color = Color.White,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                )
                .padding(Spacing.l)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = HINT_BACKDROP_ALPHA), RoundedCornerShape(Radius.card))
                .padding(Spacing.m)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/**
 * The scanner as on iOS: a bar with the title and "Cancel" on the leading
 * edge above the black camera area.
 */
@Composable
private fun ScannerFrame(onClose: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    val colors = studAppColors()
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        StudAppMainNavBar(
            title = stringResource(R.string.connect_scan),
            modifier = Modifier.background(colors.background),
            leading = {
                TextButton(onClick = onClose) {
                    Text(stringResource(R.string.connect_cancel), style = MaterialTheme.typography.bodyLarge)
                }
            },
        )
        Box(Modifier.fillMaxSize(), content = content)
    }
}

/**
 * Frame analysis on [executor]: each QR code text is reported once in a row,
 * so a foreign code held in front of the camera is not refused again and again.
 */
private fun qrAnalysis(executor: Executor, onCode: (String) -> Unit): ImageAnalysis {
    val decoder = QrFrameDecoder()
    var last: String? = null
    return ImageAnalysis.Builder()
        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
        .build()
        .also { useCase ->
            useCase.setAnalyzer(executor) { image ->
                val text = image.use { decodeFrame(decoder, it) }
                if (text != null && text != last) {
                    last = text
                    onCode(text)
                }
            }
        }
}

/** The luminance plane of a camera frame, handed to [decoder]. */
private fun decodeFrame(decoder: QrFrameDecoder, image: ImageProxy): String? {
    val plane = image.planes.firstOrNull() ?: return null
    val buffer = plane.buffer
    val bytes = ByteArray(buffer.remaining()).also { buffer.get(it) }
    return decoder.decode(bytes, image.width, image.height, plane.rowStride)
}

private const val REFUSED_HINT_MS = 2_500L
private const val HINT_BACKDROP_ALPHA = 0.6f
