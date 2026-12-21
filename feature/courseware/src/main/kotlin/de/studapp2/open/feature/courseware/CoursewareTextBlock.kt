// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.ExternalLinkSanitizer
import de.studapp2.open.core.domain.courseware.CoursewareBlock
import de.studapp2.open.core.domain.courseware.CoursewareFileKind
import de.studapp2.open.core.domain.courseware.CoursewareFileLinks
import de.studapp2.open.core.domain.courseware.CoursewareText
import de.studapp2.open.ui.components.RichTextFileLink
import de.studapp2.open.ui.components.StudAppRichText
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * A text block: the HTML through the app's rich-text allow-list, split at its
 * pictures so the instance's own images show natively in between. External
 * images are never loaded; they become a link the person may open. A link
 * to a file of the instance shows the file's type icon and opens the file
 * in the app, like a download block. Text beyond 256 KiB is cut before
 * parsing and points to the web.
 */
@Composable
internal fun CoursewareTextBlock(block: CoursewareBlock.Text, handlers: BlockHandlers) {
    val split = remember(
        block.html,
        handlers.instanceHosts,
    ) { CoursewareText.split(block.html, handlers.instanceHosts) }
    val colors = studAppColors()
    // The opener may be a new lambda on every pass; the text is parsed again only when the hosts change.
    val openFile by rememberUpdatedState(handlers.openFile)
    val fileLink = remember(handlers.instanceHosts) {
        coursewareFileLink(handlers.instanceHosts) { fileId, kind -> openFile(fileId, kind) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        split.segments.forEach { segment ->
            when (segment) {
                is CoursewareText.Segment.Html -> StudAppRichText(
                    html = segment.html,
                    style = MaterialTheme.typography.bodyLarge.copy(color = colors.onBackground),
                    linkColor = colors.accentOnSoft,
                    fileLink = fileLink,
                )
                is CoursewareText.Segment.InternalImage -> CoursewareImage(segment, handlers.images)
                is CoursewareText.Segment.ExternalImage -> ExternalImage(segment, handlers.openExternal)
            }
        }
        if (split.truncated) FallbackRow(stringResource(R.string.courseware_truncated), onOpen = handlers.openWeb)
    }
}

/**
 * Resolves the links of a text block: one to a file of the instance becomes a
 * file link with the icon of its type (from the file name, where the address
 * names it) that opens through [openFile]; every other link stays as it is.
 */
internal fun coursewareFileLink(
    instanceHosts: Set<String>,
    openFile: (String, CoursewareFileKind?) -> Unit,
): (String) -> RichTextFileLink? = { href ->
    CoursewareFileLinks.link(href, instanceHosts)?.let { file ->
        val mimeType = CoursewareFileLinks.mimeTypeOf(file.fileName)
        RichTextFileLink(mimeType) { openFile(file.fileId, fileKindOf(mimeType)) }
    }
}

/** The kind a linked file is opened as: audio and video keep their size limit. */
internal fun fileKindOf(mimeType: String?): CoursewareFileKind = when {
    mimeType?.startsWith("audio/") == true -> CoursewareFileKind.Audio
    mimeType?.startsWith("video/") == true -> CoursewareFileKind.Video
    else -> CoursewareFileKind.Download
}

@Composable
private fun ExternalImage(image: CoursewareText.Segment.ExternalImage, openExternal: (String) -> Unit) {
    val label = image.alt?.let { stringResource(R.string.courseware_external_image_named, it) }
        ?: stringResource(R.string.courseware_external_image)
    if (ExternalLinkSanitizer.isSafe(image.url)) {
        ActionRow(
            Icons.Outlined.Image,
            label,
            ExternalLinkSanitizer.hostOf(image.url).orEmpty(),
        ) { openExternal(image.url) }
    } else {
        image.alt?.let { BodyText(it) }
    }
}

/** An instance picture, loaded once it is on screen; its description is `alt`, else the file name. */
@Composable
private fun CoursewareImage(image: CoursewareText.Segment.InternalImage, loader: CoursewareImageLoader?) {
    val description = image.alt ?: image.fileName ?: stringResource(R.string.courseware_image_unavailable)
    val widthPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    var bitmap by remember(image.fileId) { mutableStateOf<Bitmap?>(loader?.cached(image.fileId)) }
    var failed by remember(image.fileId) { mutableStateOf(loader == null) }
    LaunchedEffect(image.fileId, loader) {
        if (bitmap == null && loader != null) {
            bitmap = loader.load(image.fileId, widthPx)
            failed = bitmap == null
        }
    }
    val shown = bitmap
    when {
        shown != null -> Image(
            bitmap = shown.asImageBitmap(),
            contentDescription = description,
            contentScale = ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth().testTag("courseware.image"),
        )
        failed -> Text(
            stringResource(R.string.courseware_image_unavailable) + ": " + description,
            style = MaterialTheme.typography.bodySmall,
            color = studAppColors().onSurfaceVariant,
        )
        else -> {
            val loading = stringResource(R.string.courseware_image_loading)
            Box(
                Modifier.fillMaxWidth().height(PLACEHOLDER_HEIGHT).semantics { contentDescription = loading },
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(Modifier.size(24.dp))
            }
        }
    }
}

private val PLACEHOLDER_HEIGHT = 160.dp
