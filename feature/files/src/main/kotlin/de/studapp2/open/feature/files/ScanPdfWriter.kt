// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.media.ExifInterface
import java.io.File

/** A4 in PDF points (1/72 inch). */
internal const val A4_WIDTH_PT = 595
internal const val A4_HEIGHT_PT = 842

/** White border around each photographed page. */
private const val PAGE_MARGIN_PT = 24f

/**
 * Longest edge a photo is decoded to. A4 at roughly 190 dpi – sharp enough to read
 * a printed page, small enough that one page at a time stays far below the heap.
 */
private const val MAX_DECODE_EDGE_PX = 2200

/** Where a photographed page sits on its A4 page, in points. */
internal data class PlacedImage(val left: Float, val top: Float, val width: Float, val height: Float)

/** Centres an image on an A4 page inside the margin, keeping its aspect ratio. */
internal fun placeOnA4(imageWidth: Int, imageHeight: Int): PlacedImage {
    val boxWidth = A4_WIDTH_PT - 2 * PAGE_MARGIN_PT
    val boxHeight = A4_HEIGHT_PT - 2 * PAGE_MARGIN_PT
    val scale = minOf(boxWidth / imageWidth, boxHeight / imageHeight)
    val width = imageWidth * scale
    val height = imageHeight * scale
    return PlacedImage((A4_WIDTH_PT - width) / 2f, (A4_HEIGHT_PT - height) / 2f, width, height)
}

/**
 * Writes one A4 page per photo into [target]. False, and no file, when there is no
 * photo or one of them cannot be read: a document never lacks a page unnoticed.
 * Uses the platform's own PDF writer: the scan never passes through a library that
 * reports anything elsewhere.
 */
internal fun writeScanPdf(photos: List<File>, target: File): Boolean {
    if (photos.isEmpty()) return false
    val document = PdfDocument()
    return try {
        photos.forEachIndexed { index, photo ->
            val bitmap = decodeUpright(photo) ?: return false
            val page = document.startPage(PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, index + 1).create())
            val place = placeOnA4(bitmap.width, bitmap.height)
            val bounds = RectF(place.left, place.top, place.left + place.width, place.top + place.height)
            page.canvas.drawBitmap(bitmap, null, bounds, Paint(Paint.FILTER_BITMAP_FLAG))
            document.finishPage(page)
            bitmap.recycle()
        }
        target.outputStream().use { document.writeTo(it) }
        true
    } finally {
        document.close()
    }
}

/**
 * Decodes a camera photo downsampled and turned the way it was held. Shared with
 * the text recognition, which reads the same picture the PDF shows.
 */
internal fun decodeUpright(photo: File): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(photo.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_DECODE_EDGE_PX) sample *= 2
    val bitmap = BitmapFactory.decodeFile(photo.path, BitmapFactory.Options().apply { inSampleSize = sample })
        ?: return null
    val orientation = ExifInterface(photo.path)
        .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    val degrees = rotationDegrees(orientation)
    if (degrees == 0) return bitmap
    val turn = Matrix().apply { postRotate(degrees.toFloat()) }
    val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, turn, true)
    if (rotated !== bitmap) bitmap.recycle()
    return rotated
}

/** Clockwise turn a camera's EXIF orientation asks for; mirrored variants are not produced by cameras. */
internal fun rotationDegrees(exifOrientation: Int): Int = when (exifOrientation) {
    ExifInterface.ORIENTATION_ROTATE_90 -> 90
    ExifInterface.ORIENTATION_ROTATE_180 -> 180
    ExifInterface.ORIENTATION_ROTATE_270 -> 270
    else -> 0
}
