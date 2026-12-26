// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import android.graphics.Bitmap
import android.util.Base64
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.studapp2.open.core.domain.courseware.CoursewareBlock
import de.studapp2.open.core.domain.courseware.CoursewareFileKind
import de.studapp2.open.core.domain.courseware.CoursewareFormulas
import de.studapp2.open.core.domain.courseware.CoursewareText
import de.studapp2.open.ui.components.FileTypeIconSvg
import de.studapp2.open.ui.components.LocalHtmlAsText
import de.studapp2.open.ui.components.StudAppHtmlView
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * A text block with its layout: the sanitized HTML in a locked-down web view,
 * pictures where the author put them. The web view only shows `data:`
 * images, so the instance's own pictures are loaded natively once the block
 * is on screen and handed over as data addresses; until then, and when one
 * cannot be shown or comes after the first [MAX_PICTURES], its placeholder
 * stays. External pictures are links the
 * person may open, never loaded. A link to a file of the instance starts
 * with the file's type icon (as in the files area) and opens the file in the
 * app, like a download block. Formulas are typeset before the text shows, so
 * it does not jump. Text beyond 256 KiB is cut before parsing and
 * points to the web.
 */
@Composable
internal fun CoursewareTextBlock(block: CoursewareBlock.Text, handlers: BlockHandlers) {
    val rich = remember(block.html, handlers.instanceHosts) { CoursewareText.parse(block.html, handlers.instanceHosts) }
    val widthPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    var sources by remember(rich) { mutableStateOf(emptyMap<String, String>()) }
    val colors = studAppColors()
    val icons = remember(rich, colors) {
        CoursewareImageData.withFileIcons(rich, colors.accentSoft, colors.accentOnSoft)
    }
    val html = typesetFormulas(icons.html)
    val openFile by rememberUpdatedState(handlers.openFile)
    LaunchedEffect(rich, handlers.images) {
        val loader = handlers.images ?: return@LaunchedEffect
        if (rich.images.isEmpty()) return@LaunchedEffect
        // One update for all pictures: each reload of the web view measures its height anew.
        val loaded = coroutineScope {
            rich.images.take(MAX_PICTURES).map { image ->
                async {
                    image.fileId to loader.load(image.fileId, widthPx)?.let { CoursewareImageData.dataAddress(it) }
                }
            }.awaitAll()
        }.mapNotNull { (id, address) -> address?.let { id to it } }.toMap()
        if (loaded.isNotEmpty()) sources = loaded
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        if (rich.hasVisibleContent && html != null) {
            StudAppHtmlView(
                html = CoursewareImageData.filled(icons.copy(html = html), sources),
                onOpenLink = handlers.openExternal,
                appLinkScheme = CoursewareText.FILE_LINK_SCHEME,
                onOpenAppLink = { address -> openFileLink(address, openFile) },
            )
        }
        if (rich.truncated) TruncatedNote(handlers.openWeb)
    }
}

/** [html] with its formulas typeset; `null` while that is under way. */
@Composable
private fun typesetFormulas(html: String): String? {
    // Where no web view draws, no picture would show either.
    if (!CoursewareFormulas.mayContain(html) || LocalHtmlAsText.current || LocalInspectionMode.current) return html
    val context = LocalContext.current
    val color = studAppColors().onBackground.toArgb()
    val fontPx = with(LocalDensity.current) { HTML_BODY_SP.sp.toPx() }
    val typeset by produceState<String?>(null, html, color, fontPx) {
        value = null
        value = CoursewareFormulaImages.typeset(html, context, color, fontPx)
    }
    return typeset
}

/** Size of [StudAppHtmlView]'s body text. */
private const val HTML_BODY_SP = 16

/**
 * Opens a file link of a text block ([CoursewareText.FILE_LINK_SCHEME]) through
 * [openFile]; audio and video by their kind, so their size limit applies.
 */
internal fun openFileLink(address: String, openFile: (String, CoursewareFileKind?) -> Unit) {
    val target = CoursewareText.fileLinkTarget(address) ?: return
    openFile(target.fileId, fileKindOf(target.mimeType))
}

/** The kind a linked file is opened as: audio and video keep their size limit. */
internal fun fileKindOf(mimeType: String?): CoursewareFileKind = when {
    mimeType?.startsWith("audio/") == true -> CoursewareFileKind.Audio
    mimeType?.startsWith("video/") == true -> CoursewareFileKind.Video
    else -> CoursewareFileKind.Download
}

/** Puts loaded pictures and file icons into the HTML of a text block. */
internal object CoursewareImageData {
    private const val JPEG_QUALITY = 82
    private val FILE_ICON = Regex("src=\"${CoursewareText.FILE_ICON_SCHEME}:([^\"]*)\"")

    /** [rich] with each file link's icon placeholder replaced by the icon in [background] and [tint]. */
    fun withFileIcons(rich: CoursewareText.Rich, background: Color, tint: Color): CoursewareText.Rich {
        if ("${CoursewareText.FILE_ICON_SCHEME}:" !in rich.html) return rich
        val html = FILE_ICON.replace(rich.html) { match ->
            "src=\"" + FileTypeIconSvg.dataAddress(match.groupValues[1], background, tint) + "\""
        }
        return rich.copy(html = html)
    }

    /** [rich]'s HTML with each loaded picture's placeholder replaced by its data address. */
    fun filled(rich: CoursewareText.Rich, sources: Map<String, String>): String =
        rich.images.fold(rich.html) { html, image ->
            sources[image.fileId]?.let { html.replace("src=\"${image.placeholderSource}\"", "src=\"$it\"") } ?: html
        }

    /** A `data:` address of [bitmap]: PNG when it has transparency, JPEG otherwise. */
    suspend fun dataAddress(bitmap: Bitmap): String = withContext(Dispatchers.Default) {
        val png = bitmap.hasAlpha()
        val bytes = ByteArrayOutputStream().also {
            bitmap.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it)
        }.toByteArray()
        val mime = if (png) "image/png" else "image/jpeg"
        "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
    }
}

/** Most pictures one text loads. */
private const val MAX_PICTURES = 60
