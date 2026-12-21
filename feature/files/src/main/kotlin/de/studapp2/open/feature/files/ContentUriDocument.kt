// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import de.studapp2.open.core.domain.UploadDocument
import java.io.FileNotFoundException
import java.io.InputStream

/**
 * A document picked through the Storage Access Framework. The caller holds the
 * permission grant for [uri]; the repository reads it off the main thread.
 */
internal class ContentUriDocument(
    private val resolver: ContentResolver,
    private val uri: Uri,
) : UploadDocument {
    override fun describe(): UploadDocument.Description {
        val mimeType = resolver.getType(uri) ?: DEFAULT_MIME
        val fallback = UploadDocument.Description(DEFAULT_NAME, mimeType, null)
        return resolver.query(uri, null, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use fallback
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            UploadDocument.Description(
                name = nameIdx.takeIf { it >= 0 }?.let(cursor::getString)?.takeIf { it.isNotBlank() }
                    ?: DEFAULT_NAME,
                mimeType = mimeType,
                size = sizeIdx.takeIf { it >= 0 && !cursor.isNull(it) }?.let(cursor::getLong),
            )
        } ?: fallback
    }

    override fun open(): InputStream = resolver.openInputStream(uri) ?: throw FileNotFoundException(uri.scheme)

    private companion object {
        const val DEFAULT_NAME = "upload"
        const val DEFAULT_MIME = "application/octet-stream"
    }
}
