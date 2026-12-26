// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.Folder
import de.studapp2.open.core.domain.OpenedFileRecord
import de.studapp2.open.core.domain.UploadDocument
import de.studapp2.open.core.repository.FileRepository
import de.studapp2.open.core.repository.FileTreeSyncSession
import de.studapp2.open.core.repository.PERSONAL_FILES_COURSE_ID
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.jsonapi.JsonApiResourceObject
import de.studapp2.open.data.net.openTransportConnection
import de.studapp2.open.data.persistence.dao.FileDao
import de.studapp2.open.data.persistence.entity.FileOpenEntity
import de.studapp2.open.data.persistence.entity.FileRefEntity
import de.studapp2.open.data.persistence.entity.FolderEntity
import de.studapp2.open.data.persistence.relId
import de.studapp2.open.data.persistence.sync.emptyIfAbsent
import de.studapp2.open.data.persistence.toFileRefEntity
import de.studapp2.open.data.persistence.toFolderEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URL

class FileRepositoryImpl(
    private val dao: FileDao,
    private val jsonApiClient: JsonApiClient,
    private val treeSession: FileTreeSyncSession,
) : FileRepository {

    override fun getCourseRootFolders(courseId: String, orgId: String): Flow<List<Folder>> =
        dao.getCourseRootFolders(courseId, orgId).map { it.map(FolderEntity::toDomain) }

    override fun getSubfolders(parentFolderId: String, orgId: String): Flow<List<Folder>> =
        dao.getSubfolders(parentFolderId, orgId).map { it.map(FolderEntity::toDomain) }

    override fun getFiles(folderId: String, orgId: String): Flow<List<FileRef>> =
        dao.getFiles(folderId, orgId).map { it.map(FileRefEntity::toDomain) }

    override fun getRecentFiles(orgId: String, limit: Int): Flow<List<FileRef>> =
        dao.getRecentFiles(orgId, limit).map { it.map(FileRefEntity::toDomain) }

    override suspend fun recordFileOpen(fileId: String, orgId: String) {
        dao.recordOpen(
            FileOpenEntity(
                fileId = fileId,
                orgId = orgId,
                openedAt = System.currentTimeMillis() / 1000,
            ),
        )
    }

    override fun openedFiles(orgId: String, limit: Int): Flow<List<FileRef>> =
        dao.getOpenedFiles(orgId, limit).map { it.map(FileRefEntity::toDomain) }

    override suspend fun openedFileTrail(orgId: String): List<OpenedFileRecord> = dao.getOpenedFileTrail(orgId).map {
        OpenedFileRecord(
            fileId = it.fileId,
            name = it.name,
            mimeType = it.mimeType,
            size = it.size,
            openedAt = it.openedAt,
        )
    }

    override fun providedFiles(orgId: String, userId: String?, limit: Int): Flow<List<FileRef>> = dao.getProvidedFiles(
        orgId,
        PERSONAL_FILES_COURSE_ID,
        userId,
        limit,
    )
        .map { it.map(FileRefEntity::toDomain) }

    override fun uploadedByMeFiles(orgId: String, userId: String, limit: Int): Flow<List<FileRef>> =
        dao.getUploadedByMe(orgId, userId, limit).map { it.map(FileRefEntity::toDomain) }

    override fun personalFiles(orgId: String, limit: Int): Flow<List<FileRef>> = dao.getPersonalFiles(
        orgId,
        PERSONAL_FILES_COURSE_ID,
        limit,
    )
        .map { it.map(FileRefEntity::toDomain) }

    override fun getCourseFiles(courseId: String, orgId: String): Flow<List<FileRef>> =
        dao.getFilesForCourse(courseId, orgId).map { it.map(FileRefEntity::toDomain) }

    override suspend fun syncCourseFilesPreview(courseId: String, orgId: String, force: Boolean) {
        // The Files root asks for every listed course on every visit; one pass
        // per session is enough, since the previews render from the cache.
        val key = treeSession.key(orgId, courseId)
        if (!treeSession.claim(key, force)) return
        var crawled = false
        try {
            syncCourseTree(courseId, orgId)
            crawled = true
        } finally {
            // Also when the person leaves the screen halfway.
            if (!crawled) treeSession.release(key)
        }
    }

    /**
     * Pulls a course's complete file tree with two paginated reads instead of a
     * request pair per folder.
     *
     * Both range routes answer recursively: `/courses/{id}/folders` lists every
     * folder of the course and `/courses/{id}/file-refs` every file, each with
     * the folder it sits in as its `parent`. Walking folder by folder instead
     * cost a course with 170 folders some 340 requests, each waiting for the one
     * before it, and still had to guess the hierarchy.
     */
    private suspend fun syncCourseTree(courseId: String, orgId: String) {
        val folders = fetchCourseFolders(courseId, orgId)
        val folderIds = folders.mapTo(mutableSetOf()) { it.id }
        val files = emptyIfAbsent {
            fetchAll("/courses/$courseId/file-refs") { res ->
                // A file whose folder the folder route did not list sits in one
                // the account may not read. Keeping it would show a file with no
                // reachable place in the tree.
                val parent = res.relId("parent")?.takeIf { it in folderIds }
                parent?.let { res.toFileRefEntity(orgId, folderId = it, courseId = courseId) }
            }
        }
        dao.reconcileCourseTree(courseId, orgId, folders, files)
    }

    /**
     * Every folder of the course, at every depth, with its real parent. None
     * for a course whose file area is switched off or closed to the account.
     */
    private suspend fun fetchCourseFolders(courseId: String, orgId: String): List<FolderEntity> = emptyIfAbsent {
        fetchAll("/courses/$courseId/folders") { it.toFolderEntity(orgId, courseId = courseId) }
    }

    /** All rows of a list route. */
    private suspend fun <T> fetchAll(path: String, decode: (JsonApiResourceObject) -> T?): List<T> =
        jsonApiClient.withNegotiatedPageSize { size ->
            jsonApiClient.paginate(path, pageSize = size, decoder = decode).toList().flatten()
        }

    override suspend fun allFolders(orgId: String): List<Folder> = dao.getAllFolders(orgId).map(FolderEntity::toDomain)

    override suspend fun allFiles(orgId: String): List<FileRef> = dao.getAllFiles(orgId).map(FileRefEntity::toDomain)

    override suspend fun getFolder(id: String, orgId: String): Folder? = dao.getFolderById(id, orgId)?.toDomain()

    override suspend fun getFileRef(id: String, orgId: String): FileRef? = dao.getFileById(id, orgId)?.toDomain()

    override suspend fun syncCourseRoot(courseId: String, orgId: String) {
        // One read brings the course's folders at every depth, each carrying its
        // parent, so the browser gets the real hierarchy rather than every
        // subfolder flattened onto the course's top level.
        dao.reconcileCourseFolders(courseId, orgId, fetchCourseFolders(courseId, orgId))
    }

    override suspend fun syncUserRoot(orgId: String) {
        // Personal files live under the real user id; cache them under the
        // synthetic PERSONAL_FILES_COURSE_ID so the course-scoped browser reuses
        // the same tree drill-down + file-ref logic.
        val userId = jsonApiClient.currentUserId() ?: throw IOException("user id not resolved")
        // The answer holds every depth, as in [syncCourseRoot].
        val fresh = fetchAll("/users/$userId/folders") { res ->
            res.toFolderEntity(orgId, courseId = PERSONAL_FILES_COURSE_ID)
        }
        dao.reconcileCourseFolders(PERSONAL_FILES_COURSE_ID, orgId, fresh)
    }

    override suspend fun syncFolder(folderId: String, courseId: String?, orgId: String) {
        // A course with 900-odd files needs a handful of pages at the
        // negotiated size instead of dozens at the documented 30, and every
        // page costs one serial round-trip because its successor is only known
        // from `links.next`.
        val subfolders = fetchAll("/folders/$folderId/folders") { res ->
            res.toFolderEntity(orgId, courseId = courseId, parentFolderId = folderId)
        }
        val files = fetchAll("/folders/$folderId/file-refs") { res ->
            res.toFileRefEntity(orgId, folderId = folderId, courseId = courseId)
        }

        dao.reconcileFolder(folderId, orgId, subfolders, files)
    }

    override suspend fun uploadFile(
        folderId: String,
        courseId: String?,
        document: UploadDocument,
        orgId: String,
    ): Boolean = withContext(Dispatchers.IO) {
        val ok = suspendCatching {
            val meta = document.describe()
            jsonApiClient.uploadMultipart(
                path = "/folders/$folderId/file-refs",
                fileName = meta.name,
                mimeType = meta.mimeType,
                size = meta.size,
                // Opened per attempt, so the one 401 retry gets a fresh stream
                // instead of an already-consumed one.
                openStream = document::open,
            )
        }.getOrDefault(false)
        // Also after a failure: when only the answer was lost, the file shows up in its folder.
        suspendCatching { syncFolder(folderId, courseId, orgId) }
        ok
    }

    override suspend fun downloadContent(file: FileRef, openSink: (fileName: String) -> OutputStream): Boolean {
        // Stud.IP's `meta.download-url` (/sendfile.php) IGNORES the bearer and
        // 302-redirects to the HTML login page. The OAuth2-authenticated JSON:API
        // content route honours the bearer and returns the bytes directly (mirrors
        // iOS). Same origin as the API base, so the token always attaches.
        if (!file.isDownloadable) return false
        val token = jsonApiClient.currentToken() ?: return false
        val url = "${jsonApiClient.baseUrl}/file-refs/${file.id}/content"
        return withContext(Dispatchers.IO) {
            fetchContent(url, "Bearer $token") { openSink(safeFileName(file.name)) }
        }
    }
}

/**
 * Streams [url] into the sink over HTTPS only, attaching [authHeader] and the
 * TLS rule (TLS 1.3 preferred, TLS 1.2 minimum) – or over plain HTTP to the
 * local test server on loopback where the platform policy permits it, i.e. in
 * debug builds ([openTransportConnection]). Returns true on a 2xx; false on any
 * failure, including a redirect (which would carry the bearer to whatever host
 * it names). A cancelled caller ends it with the next piece that arrives.
 */
private suspend fun fetchContent(url: String, authHeader: String, openSink: () -> OutputStream): Boolean {
    val conn = runCatching { openTransportConnection(URL(url)) }.getOrNull() ?: return false
    return try {
        conn.connectTimeout = CONNECT_TIMEOUT_MS
        conn.readTimeout = READ_TIMEOUT_MS
        conn.instanceFollowRedirects = false
        conn.setRequestProperty("Authorization", authHeader)
        if (conn.responseCode !in HTTP_SUCCESS) return false
        conn.inputStream.use { input -> openSink().use { input.copyWhileActive(it) } }
        true
    } catch (ignored: IOException) {
        false
    } finally {
        conn.disconnect()
    }
}

/** Copies like [InputStream.copyTo], but stops when the coroutine is cancelled. */
internal suspend fun InputStream.copyWhileActive(sink: OutputStream) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        currentCoroutineContext().ensureActive()
        val count = read(buffer)
        if (count < 0) return
        sink.write(buffer, 0, count)
    }
}

private const val CONNECT_TIMEOUT_MS = 30_000
private const val READ_TIMEOUT_MS = 60_000
private val HTTP_SUCCESS = 200..299

/**
 * Sanitises a server-supplied file name before it becomes part of a local path
 * or a Downloads entry (path-traversal defense): drop directory components, replace
 * separators/control/quote chars, never empty, never `.`/`..` (the directory
 * itself or its parent, not a file) and at most [MAX_FILE_NAME_BYTES] UTF-8
 * bytes, the file-system limit – a longer name failed the download.
 */
internal fun safeFileName(raw: String): String {
    val base = File(raw).name.trim()
    val cleaned = base.replace(UNSAFE_FILE_NAME_CHARS, "_")
    if (cleaned.isBlank() || cleaned.all { it == '.' }) return FALLBACK_FILE_NAME
    return fitFileName(cleaned)
}

private val UNSAFE_FILE_NAME_CHARS = Regex("[\\\\/\\u0000-\\u001F\\u007F\"]")
private const val FALLBACK_FILE_NAME = "download"
internal const val MAX_FILE_NAME_BYTES = 255
private const val MAX_KEPT_EXTENSION_CHARS = 16

/** Shortens [name] to the byte limit, keeping a short extension and whole code points. */
private fun fitFileName(name: String): String {
    if (name.toByteArray(Charsets.UTF_8).size <= MAX_FILE_NAME_BYTES) return name
    val dot = name.lastIndexOf('.')
    val extension = if (dot > 0 && name.length - dot <= MAX_KEPT_EXTENSION_CHARS) name.substring(dot) else ""
    val budget = MAX_FILE_NAME_BYTES - extension.toByteArray(Charsets.UTF_8).size
    val stem = StringBuilder()
    var used = 0
    var i = 0
    val body = name.substring(0, name.length - extension.length)
    while (i < body.length) {
        val codePoint = body.codePointAt(i)
        val size = String(Character.toChars(codePoint)).toByteArray(Charsets.UTF_8).size
        if (used + size > budget) break
        stem.appendCodePoint(codePoint)
        used += size
        i += Character.charCount(codePoint)
    }
    return stem.toString() + extension
}
