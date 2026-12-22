// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.theme.studAppColors

/** File category derived from a MIME type; selects the icon of [StudAppFileTypeIcon]. */
enum class FileTypeBucket {
    /** PDF documents. */
    PDF,

    /** Any `image/` type. */
    IMAGE,

    /** Any `audio/` type. */
    AUDIO,

    /** Any `video/` type. */
    VIDEO,

    /** Zip, tar, gzip, 7z and rar archives. */
    ARCHIVE,

    /** Word documents. */
    OFFICE_WORD,

    /** Excel spreadsheets. */
    OFFICE_EXCEL,

    /** PowerPoint presentations. */
    OFFICE_PPT,

    /** Any `text/` type. */
    TEXT,

    /** Everything else. */
    GENERIC,
    ;

    companion object {
        private val pdfMimeTypes = setOf("application/pdf", "application/x-pdf")
        private val wordMimeTypes = setOf(
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        )
        private val excelMimeTypes = setOf(
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        )
        private val pptMimeTypes = setOf(
            "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        )
        private val archiveMimeTypes = setOf(
            "application/zip",
            "application/x-zip-compressed",
            "application/x-tar",
            "application/x-gzip",
            "application/x-7z-compressed",
            "application/x-rar-compressed",
        )

        // Top-level prefix → bucket (checked after the exact PDF set).
        private val prefixBuckets = listOf(
            "image/" to IMAGE,
            "audio/" to AUDIO,
            "video/" to VIDEO,
            "text/" to TEXT,
        )

        // Exact MIME-set membership → bucket (checked after prefixes).
        private val exactBuckets = listOf(
            wordMimeTypes to OFFICE_WORD,
            excelMimeTypes to OFFICE_EXCEL,
            pptMimeTypes to OFFICE_PPT,
            archiveMimeTypes to ARCHIVE,
        )

        /** Maps a MIME type (case-insensitive) onto its bucket; unknown types yield [GENERIC]. */
        fun from(mimeType: String): FileTypeBucket {
            val l = mimeType.lowercase()
            if (l in pdfMimeTypes) return PDF
            prefixBuckets.firstOrNull { l.startsWith(it.first) }?.let { return it.second }
            return exactBuckets.firstOrNull { l in it.first }?.second ?: GENERIC
        }
    }
}

// Material-vector fallback per bucket (PDF maps to null = Stud.IP bib-pdf symbol).
private val bucketVectors: Map<FileTypeBucket, ImageVector> = mapOf(
    FileTypeBucket.IMAGE to Icons.Filled.Image,
    FileTypeBucket.AUDIO to Icons.Filled.MusicNote,
    FileTypeBucket.VIDEO to Icons.Filled.Movie,
    FileTypeBucket.ARCHIVE to Icons.Filled.FolderZip,
    FileTypeBucket.OFFICE_WORD to Icons.Filled.Description,
    FileTypeBucket.OFFICE_EXCEL to Icons.Filled.TableChart,
    FileTypeBucket.OFFICE_PPT to Icons.Filled.Slideshow,
    FileTypeBucket.TEXT to Icons.AutoMirrored.Filled.Article,
    FileTypeBucket.GENERIC to Icons.AutoMirrored.Filled.InsertDriveFile,
)

/** Material-vector fallback for non-PDF buckets (null = use the Stud.IP bib-pdf symbol). */
internal fun FileTypeBucket.vector(): ImageVector? = bucketVectors[this]

/**
 * Visual style of [StudAppFileTypeIcon]: list-row tile, widget tile, large
 * cover tile, or the list-row look filling the size its modifier gives
 * (inline in text, where the size follows the font).
 */
enum class FileTypeIconStyle { LIST_ROW, WIDGET_TILE, COVER_LARGE, INLINE }

/**
 * MIME-type-based file icon – single source of truth, mirroring the SwiftUI
 * `StudAppFileTypeIcon`. PDFs use the authentic Stud.IP `bib-pdf` glyph; other
 * buckets use Material vectors (the Android idiom equivalent of the iOS SF-Symbol
 * fallbacks). Three styles match iOS: list-row tile, widget tile, cover-large.
 */
@Composable
fun StudAppFileTypeIcon(
    mimeType: String,
    modifier: Modifier = Modifier,
    style: FileTypeIconStyle = FileTypeIconStyle.LIST_ROW,
) {
    StudAppFileTypeIcon(FileTypeBucket.from(mimeType), modifier, style)
}

/** The icon of a file category [bucket]; see the MIME-type variant. */
@Composable
fun StudAppFileTypeIcon(
    bucket: FileTypeBucket,
    modifier: Modifier = Modifier,
    style: FileTypeIconStyle = FileTypeIconStyle.LIST_ROW,
) {
    val colors = studAppColors()
    val vector = bucket.vector()

    when (style) {
        FileTypeIconStyle.LIST_ROW -> Tile(
            modifier,
            32.dp,
            18.dp,
            8.dp,
            colors.accentSoft,
            colors.accentOnSoft,
            vector,
        )
        FileTypeIconStyle.WIDGET_TILE -> Tile(
            modifier,
            28.dp,
            16.dp,
            6.dp,
            colors.accent,
            Color.White,
            vector,
        )
        FileTypeIconStyle.COVER_LARGE -> Tile(
            modifier,
            72.dp,
            36.dp,
            12.dp,
            colors.accentSoft,
            colors.accentOnSoft,
            vector,
        )
        FileTypeIconStyle.INLINE -> InlineTile(modifier, colors.accentSoft, colors.accentOnSoft, vector)
    }
}

/** The list-row tile at the size [modifier] gives it, glyph and corners in proportion. */
@Composable
private fun InlineTile(modifier: Modifier, bg: Color, tint: Color, vector: ImageVector?) {
    Box(
        modifier = modifier
            .background(bg, RoundedCornerShape(percent = INLINE_CORNER_PERCENT))
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        val glyph = Modifier.fillMaxSize(INLINE_GLYPH_FRACTION)
        if (vector == null) {
            val pdf = painterResource(StudAppSymbol.BibPdf.drawableRes)
            Icon(pdf, contentDescription = null, tint = tint, modifier = glyph)
        } else {
            Icon(vector, contentDescription = null, tint = tint, modifier = glyph)
        }
    }
}

// Same proportions as the list-row tile (18 dp glyph, 8 dp corners on 32 dp).
private const val INLINE_GLYPH_FRACTION = 18f / 32f
private const val INLINE_CORNER_PERCENT = 25

@Composable
private fun Tile(
    modifier: Modifier,
    tile: Dp,
    glyph: Dp,
    corner: Dp,
    bg: Color,
    tint: Color,
    vector: ImageVector?,
) {
    Box(
        modifier = modifier
            .size(tile)
            .background(bg, RoundedCornerShape(corner))
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        if (vector == null) {
            // PDF – authentic Stud.IP bib-pdf glyph.
            StudAppIcon(StudAppSymbol.BibPdf, contentDescription = null, size = glyph, tint = tint)
        } else {
            Icon(vector, contentDescription = null, tint = tint, modifier = Modifier.size(glyph))
        }
    }
}
