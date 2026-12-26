// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.ui.components.ButtonSize
import de.studapp2.open.ui.components.FileTypeIconStyle
import de.studapp2.open.ui.components.StudAppFileTypeIcon
import de.studapp2.open.ui.components.StudAppMainNavBar
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppPrimaryButton
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import java.io.File

/** Where the preview of one file stands. */
sealed interface PreviewPhase {
    /** The file is being downloaded. */
    data object Loading : PreviewPhase

    /** Downloaded; [noViewer] when no app on the device can show it. */
    data class Ready(val noViewer: Boolean = false) : PreviewPhase

    /** The download failed. */
    data object Failed : PreviewPhase
}

/** What the preview's buttons do. */
data class PreviewActions(
    val onClose: () -> Unit,
    val onRetry: () -> Unit,
    val onOpen: () -> Unit,
    val onShare: () -> Unit,
    val onSave: () -> Unit,
)

/**
 * The file preview of iOS `FilePreviewSheet`: it opens at once over the list and
 * downloads the file itself, showing its name and size meanwhile, an error with
 * a retry when that fails, and a bar to save a copy once the file is there.
 *
 * Android has no in-app QuickLook, so the downloaded file opens in the viewer
 * app the system picks, right after the download; the preview stays behind it
 * with Open, Share and the save bar for when the person comes back.
 */
@Composable
internal fun FilePreviewSheet(file: FileRef, handler: FileHandler, onDismiss: () -> Unit) {
    // Kept when the screen is recreated, so the file is neither fetched nor handed to the viewer again.
    var localPath by rememberSaveable(file.id) { mutableStateOf<String?>(null) }
    var noViewer by rememberSaveable(file.id) { mutableStateOf(false) }
    var saved by rememberSaveable(file.id) { mutableStateOf(false) }
    var failed by remember(file.id) { mutableStateOf(false) }
    var attempt by remember(file.id) { mutableIntStateOf(0) }
    val local = localPath?.let(::File)

    LaunchedEffect(file.id, attempt) {
        if (local?.exists() == true) return@LaunchedEffect
        localPath = null
        failed = false
        val fetched = handler.fetch(file)
        failed = fetched == null
        noViewer = fetched != null && !handler.view(fetched)
        localPath = fetched?.path
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        FilePreviewContent(
            file = file,
            phase = when {
                failed -> PreviewPhase.Failed
                local == null -> PreviewPhase.Loading
                else -> PreviewPhase.Ready(noViewer)
            },
            saved = saved,
            actions = PreviewActions(
                onClose = onDismiss,
                onRetry = { attempt++ },
                onOpen = {
                    local?.let { noViewer = !handler.view(it) }
                },
                onShare = { local?.let(handler::share) },
                onSave = { handler.save(file) { ok -> if (ok) saved = true } },
            ),
        )
    }
}

/** Stateless body of [FilePreviewSheet]. */
@Composable
fun FilePreviewContent(
    file: FileRef,
    phase: PreviewPhase,
    saved: Boolean,
    actions: PreviewActions,
    modifier: Modifier = Modifier,
) {
    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            StudAppMainNavBar(
                title = stringResource(R.string.files_preview_title),
                leading = {
                    TextButton(onClick = actions.onClose, modifier = Modifier.heightIn(min = HitTarget.minimum)) {
                        Text(stringResource(R.string.files_preview_close), color = studAppColors().accentOnSoft)
                    }
                },
            )
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                when (phase) {
                    PreviewPhase.Loading -> PreviewLoading(file)
                    PreviewPhase.Failed -> PreviewError(onRetry = actions.onRetry)
                    is PreviewPhase.Ready -> PreviewReady(file, phase.noViewer, actions)
                }
            }
            if (phase is PreviewPhase.Ready) SaveBar(saved = saved, onSave = actions.onSave)
        }
    }
}

@Composable
private fun PreviewLoading(file: FileRef) {
    val colors = studAppColors()
    val size = Formatter.formatShortFileSize(LocalContext.current, file.size)
    val a11y = stringResource(R.string.files_preview_loading_a11y)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
        modifier = Modifier
            .padding(horizontal = Spacing.l)
            .clearAndSetSemantics { contentDescription = "$a11y, ${file.name}, $size" },
    ) {
        if (LocalInspectionMode.current) {
            CircularProgressIndicator(progress = { STILL_PROGRESS }, trackColor = Color.Transparent)
        } else {
            CircularProgressIndicator()
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Text(
                file.name,
                style = rowTitleStyle(),
                fontWeight = FontWeight.Medium,
                color = colors.onBackground,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Text(size, style = footnoteStyle(), color = colors.onSurfaceVariant)
            Text(
                stringResource(R.string.files_preview_loading),
                style = footnoteStyle(),
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.xs),
            )
        }
    }
}

@Composable
private fun PreviewError(onRetry: () -> Unit) {
    val colors = studAppColors()
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
        modifier = Modifier.padding(horizontal = Spacing.l),
    ) {
        Icon(Icons.Default.Warning, contentDescription = null, tint = colors.warning, modifier = Modifier.size(44.dp))
        Text(
            stringResource(R.string.files_preview_error_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.onBackground,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.files_preview_error_message),
            style = rowTitleStyle(),
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = Spacing.l),
        )
        StudAppPrimaryButton(
            text = stringResource(R.string.files_error_retry),
            onClick = onRetry,
            size = ButtonSize.Compact,
        )
    }
}

/** Android only: the file waits in the viewer app; this offers opening it again or sharing it. */
@Composable
private fun PreviewReady(file: FileRef, noViewer: Boolean, actions: PreviewActions) {
    val colors = studAppColors()
    val size = Formatter.formatShortFileSize(LocalContext.current, file.size)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
        modifier = Modifier.padding(horizontal = Spacing.xl),
    ) {
        StudAppFileTypeIcon(mimeType = file.mimeType ?: GENERIC_FILE_MIME, style = FileTypeIconStyle.COVER_LARGE)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Text(
                file.name,
                style = rowTitleStyle(),
                fontWeight = FontWeight.Medium,
                color = colors.onBackground,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Text(size, style = footnoteStyle(), color = colors.onSurfaceVariant)
            if (noViewer) {
                Text(
                    stringResource(R.string.files_open_no_app),
                    style = footnoteStyle(),
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = Spacing.xs),
                )
            }
        }
        if (!noViewer) {
            StudAppPrimaryButton(text = stringResource(R.string.files_preview_open), onClick = actions.onOpen)
        }
        TintedButton(
            text = stringResource(R.string.files_preview_share),
            icon = { Icon(Icons.Default.Share, contentDescription = null) },
            onClick = actions.onShare,
        )
    }
}

/** The bar below the preview with "Save to Downloads", and its confirmation once saved. */
@Composable
private fun SaveBar(saved: Boolean, onSave: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = Spacing.l, vertical = Spacing.s),
    ) {
        TintedButton(
            text = stringResource(if (saved) R.string.files_save_done else R.string.files_save),
            icon = {
                Icon(if (saved) Icons.Default.CheckCircle else Icons.Default.FileDownload, contentDescription = null)
            },
            onClick = onSave,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** iOS `.bordered` with the brand tint: a pale accent fill with accent text. */
@Composable
private fun TintedButton(
    text: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = studAppColors()
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = HitTarget.minimum),
        colors = ButtonDefaults.buttonColors(containerColor = colors.accentSoft, contentColor = colors.accentOnSoft),
    ) {
        icon()
        Text(
            text,
            style = rowTitleStyle(),
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = Spacing.s),
        )
    }
}
