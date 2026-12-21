// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.courseware.CoursewareRepository
import de.studapp2.open.core.domain.courseware.CoursewareResult
import de.studapp2.open.core.repository.FileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream

/**
 * Loads the internal pictures of text blocks: metadata first, then the
 * content through the authenticated file route, decoded in memory at most as
 * wide as the screen. Nothing is written to disk (no image disk cache for
 * authenticated content); the decoded bitmaps live in a small LRU for as
 * long as the screen does.
 *
 * At most [PARALLEL] pictures load at once and none above [MAX_BYTES].
 */
class CoursewareImageLoader(
    private val repository: CoursewareRepository,
    private val files: FileRepository,
    private val decode: (ByteArray, Int) -> Bitmap? = ::decodeSampled,
) {
    private val permits = Semaphore(PARALLEL)
    private val memory = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    /** A picture already decoded for [fileId], without loading. */
    fun cached(fileId: String): Bitmap? = memory.get(fileId)

    /** The picture [fileId] at most [maxWidthPx] wide, or null when it cannot be shown. */
    suspend fun load(fileId: String, maxWidthPx: Int): Bitmap? {
        memory.get(fileId)?.let { return it }
        return permits.withPermit {
            val info = (repository.file(fileId) as? CoursewareResult.Fresh)?.value ?: return@withPermit null
            val image = info.mimeType?.startsWith("image/") != false
            if (!info.isDownloadable || !image || info.size > MAX_BYTES) return@withPermit null
            val buffer = LimitedBuffer(MAX_BYTES)
            val file = FileRef(
                id = info.id,
                name = info.name,
                description = null,
                mimeType = info.mimeType,
                size = info.size,
                mkdate = info.changedAt,
                chdate = info.changedAt,
                folderId = "",
                courseId = null,
                downloadUrl = null,
                isDownloadable = true,
                orgId = "",
            )
            if (!files.downloadContent(file) { buffer }) return@withPermit null
            withContext(Dispatchers.Default) { decode(buffer.bytes(), maxWidthPx) }?.also { memory.put(fileId, it) }
        }
    }

    /** Collects at most [limit] bytes; more fails the download instead of growing. */
    private class LimitedBuffer(private val limit: Long) : OutputStream() {
        private val out = ByteArrayOutputStream()

        override fun write(b: Int) {
            if (out.size() + 1 > limit) throw IOException("picture too large")
            out.write(b)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (out.size() + len > limit) throw IOException("picture too large")
            out.write(b, off, len)
        }

        fun bytes(): ByteArray = out.toByteArray()
    }

    companion object {
        /** Largest picture loaded (10 MB). */
        const val MAX_BYTES = 10L * 1_000 * 1_000
        const val PARALLEL = 3
        private const val CACHE_BYTES = 24 * 1_024 * 1_024
    }
}

/** Decodes [bytes] subsampled so the width is not far above [maxWidthPx]. */
internal fun decodeSampled(bytes: ByteArray, maxWidthPx: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= maxWidthPx.coerceAtLeast(1)) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}
