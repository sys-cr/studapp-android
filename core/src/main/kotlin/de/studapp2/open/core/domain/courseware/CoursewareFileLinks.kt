// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

import java.net.URI
import java.net.URLDecoder

/**
 * Recognises addresses of the instance's own files in Courseware HTML.
 *
 * Stud.IP's editor writes them in several forms: relative to the instance
 * base without a leading slash (`sendfile.php?type=0&file_id=…`), host
 * relative (`/studip/sendfile.php?…`) or absolute on the instance's host.
 * An address counts as an instance file only when
 *
 * - it has no scheme and no host (and does not start with `//`), or it is
 *   `http`/`https` on one of the instance hosts without user info,
 * - its last path segment is `sendfile.php` and its query carries exactly
 *   one `file_id` of 32 lower-case hex digits, or (for links) its path ends
 *   in `file-refs/<id>` or `file-refs/<id>/content`.
 *
 * Everything else is foreign and never loaded with the person's token.
 */
object CoursewareFileLinks {
    /** A file of the instance: its id and, where the address names it, its file name. */
    data class InstanceFile(val fileId: String, val fileName: String?)

    private const val SENDFILE = "sendfile.php"
    private const val FILE_REFS = "file-refs"
    private const val CONTENT = "content"

    /** The instance file a picture's `src` loads, or null when it is not one. */
    fun sendfile(address: String, instanceHosts: Set<String>): InstanceFile? {
        val uri = instanceUri(address, instanceHosts) ?: return null
        if (uri.rawPath.substringAfterLast('/') != SENDFILE) return null
        val query = queryParameters(uri.rawQuery)
        val fileId = query["file_id"]?.singleOrNull()?.takeIf(CoursewareIds::isFileId) ?: return null
        val fileName = query["file_name"]?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        return InstanceFile(fileId, fileName)
    }

    /** The instance file a link's `href` points to (`sendfile.php` or a `file-refs` address), or null. */
    fun link(address: String, instanceHosts: Set<String>): InstanceFile? =
        sendfile(address, instanceHosts) ?: fileRef(address, instanceHosts)

    private fun fileRef(address: String, instanceHosts: Set<String>): InstanceFile? {
        val uri = instanceUri(address, instanceHosts) ?: return null
        val segments = uri.rawPath.trimEnd('/').split('/')
        val tail = if (segments.lastOrNull() == CONTENT) segments.dropLast(1) else segments
        if (tail.size < 2 || tail[tail.size - 2] != FILE_REFS) return null
        return tail.last().takeIf(CoursewareIds::isFileId)?.let { InstanceFile(it, null) }
    }

    /** [address] parsed, when it is relative to the instance or on one of [instanceHosts]. */
    private fun instanceUri(address: String, instanceHosts: Set<String>): URI? {
        val trimmed = address.trim()
        if (trimmed.startsWith("//")) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        if (uri.rawPath.isNullOrEmpty()) return null
        val onInstance = when (uri.scheme?.lowercase()) {
            null -> uri.rawAuthority == null
            "https", "http" -> uri.rawUserInfo == null && uri.host?.lowercase()?.let { it in instanceHosts } == true
            else -> false
        }
        return uri.takeIf { onInstance }
    }

    /** All values of each query parameter, in order. */
    private fun queryParameters(rawQuery: String?): Map<String, List<String>> = rawQuery.orEmpty()
        .split('&')
        .filter { it.isNotEmpty() }
        .mapNotNull { pair ->
            val key = pair.substringBefore('=')
            val value = pair.substringAfter('=', missingDelimiterValue = "")
            runCatching { decode(key) to decode(value) }.getOrNull()
        }
        .groupBy({ it.first }, { it.second })

    private fun decode(value: String): String = URLDecoder.decode(value, Charsets.UTF_8.name())

    /**
     * [alt] when it describes the picture; null when it is empty or merely
     * repeats an address (the `src`, a URL, a `sendfile.php` call or a path),
     * which the editor writes when the author gave no description.
     */
    fun caption(alt: String?, src: String): String? {
        val text = alt?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return text.takeUnless { it == src.trim() || looksLikeAddress(it) }
    }

    private fun looksLikeAddress(text: String): Boolean =
        text.none(Char::isWhitespace) && (ADDRESS.containsMatchIn(text) || text.any { it in ADDRESS_CHARACTERS })

    private val ADDRESS = Regex(
        "^[A-Za-z][A-Za-z0-9+.-]*://|^(?:data|javascript|mailto):|^www\\.|sendfile\\.php|$FILE_REFS",
        RegexOption.IGNORE_CASE,
    )
    private const val ADDRESS_CHARACTERS = "/?&="

    /**
     * The MIME type a file name's extension stands for, or null when it is
     * unknown. Only used to choose an icon; the file itself is opened by
     * what the server says about it.
     */
    fun mimeTypeOf(fileName: String?): String? {
        val extension = fileName?.substringAfterLast('.', missingDelimiterValue = "")?.lowercase()
        return extension?.let(EXTENSIONS::get)
    }

    private val EXTENSIONS = mapOf(
        "pdf" to "application/pdf",
        "png" to "image/png",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "gif" to "image/gif",
        "webp" to "image/webp",
        "svg" to "image/svg+xml",
        "bmp" to "image/bmp",
        "heic" to "image/heic",
        "mp3" to "audio/mpeg",
        "m4a" to "audio/mp4",
        "wav" to "audio/wav",
        "ogg" to "audio/ogg",
        "oga" to "audio/ogg",
        "flac" to "audio/flac",
        "aac" to "audio/aac",
        "mp4" to "video/mp4",
        "m4v" to "video/mp4",
        "mov" to "video/quicktime",
        "webm" to "video/webm",
        "mkv" to "video/x-matroska",
        "avi" to "video/x-msvideo",
        "ogv" to "video/ogg",
        "zip" to "application/zip",
        "tar" to "application/x-tar",
        "gz" to "application/x-gzip",
        "tgz" to "application/x-gzip",
        "7z" to "application/x-7z-compressed",
        "rar" to "application/x-rar-compressed",
        "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "txt" to "text/plain",
        "csv" to "text/csv",
        "md" to "text/markdown",
    )
}
