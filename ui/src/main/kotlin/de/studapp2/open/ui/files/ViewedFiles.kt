// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.core.content.FileProvider
import de.studapp2.open.core.domain.FileRef
import java.io.File
import java.io.OutputStream

/**
 * Cache directory holding files copied out for an external viewer.
 *
 * Public because it is personal content that has to go when the session does:
 * the teardown deletes it by name, and a rename here that the teardown does not
 * follow would silently leave a user's course files on the device.
 */
const val FILES_OPEN_CACHE_DIR = "files_open"

/**
 * Lets [download] write the file [fileId] into the app-private cache, for a
 * viewer app to read. Null when that failed; nothing of it stays behind then.
 */
suspend fun Context.fetchForViewing(
    fileId: String,
    download: suspend (openSink: (fileName: String) -> OutputStream) -> Boolean,
): File? {
    var target: File? = null
    val complete = download { name ->
        val dir = File(cacheDir, "$FILES_OPEN_CACHE_DIR/${fileId.replace(UNSAFE_ID, "_")}").apply { mkdirs() }
        File(dir, name).also { target = it }.outputStream()
    }
    if (!complete) target?.delete()
    return target.takeIf { complete }
}

/** Opens [local] in a viewer app; false when no app can show it. */
fun Context.viewFile(local: File): Boolean {
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(sharedUriFor(local), mimeTypeFor(local.name))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return runCatching { startActivity(intent) }.isSuccess
}

/** The address under which another app reads [local]. */
fun Context.sharedUriFor(local: File): Uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", local)

/** MIME type from the file extension, never from the server; unknown extensions stay generic. */
fun mimeTypeFor(fileName: String): String {
    val extension = fileName.substringAfterLast('.', missingDelimiterValue = "").lowercase()
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: "application/octet-stream"
}

/** Keeps the file a screen is showing or asking about when the screen is recreated. */
val FileRefSaver: Saver<FileRef?, Any> = listSaver(
    save = { file ->
        file?.run {
            listOf(
                id, name, description, mimeType, size, mkdate, chdate,
                folderId, courseId, downloadUrl, isDownloadable, isReadable, orgId, ownerId,
            )
        }.orEmpty()
    },
    restore = { values ->
        val rest = values.iterator()
        FileRef(
            id = rest.next() as String,
            name = rest.next() as String,
            description = rest.next() as String?,
            mimeType = rest.next() as String?,
            size = rest.next() as Long,
            mkdate = rest.next() as Long,
            chdate = rest.next() as Long,
            folderId = rest.next() as String,
            courseId = rest.next() as String?,
            downloadUrl = rest.next() as String?,
            isDownloadable = rest.next() as Boolean,
            isReadable = rest.next() as Boolean,
            orgId = rest.next() as String,
            ownerId = rest.next() as String?,
        )
    },
)

private val UNSAFE_ID = Regex("[^A-Za-z0-9._-]")
