// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.os.Bundle
import android.provider.MediaStore
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.ui.files.FILES_OPEN_CACHE_DIR
import java.io.File

/**
 * Clears what downloads leave behind that ended with the app's process before
 * [startedAt] (epoch milliseconds): the unfinished entries in Downloads, which
 * nobody can see but which take up space, and the progress notifications,
 * which nothing would ever finish. The copies made for viewing and scanning
 * go when they are more than a day old; the server has the originals.
 */
suspend fun clearInterruptedDownloads(context: Context, startedAt: Long) {
    suspendCatching { deleteUnfinished(context.contentResolver, startedAt / MILLIS_PER_SECOND) }
    suspendCatching { DownloadNotifier(context).failInterrupted(startedAt) }
    listOf(FILES_OPEN_CACHE_DIR, SCAN_CACHE_DIR).forEach { dir ->
        File(context.cacheDir, dir).deleteFilesBefore(startedAt - MILLIS_PER_DAY)
    }
}

/** Deletes the files below this directory last written before [before], and the folders that leaves empty. */
private fun File.deleteFilesBefore(before: Long) {
    walkBottomUp().filter { it.isDirectory || it.lastModified() < before }.forEach { it.delete() }
}

/** The system shows an app only its own pending entries, so no other app's download is touched. */
private fun deleteUnfinished(resolver: ContentResolver, beforeSeconds: Long) {
    val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
    val query = Bundle().apply {
        putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_ONLY)
        putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${MediaStore.Downloads.DATE_ADDED} < ?")
        putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(beforeSeconds.toString()))
    }
    val unfinished = resolver.query(collection, arrayOf(MediaStore.Downloads._ID), query, null)?.use { rows ->
        generateSequence { if (rows.moveToNext()) rows.getLong(0) else null }.toList()
    }
    unfinished.orEmpty().forEach { resolver.delete(ContentUris.withAppendedId(collection, it), null, null) }
}

private const val MILLIS_PER_SECOND = 1_000L
private const val MILLIS_PER_DAY = 86_400_000L
