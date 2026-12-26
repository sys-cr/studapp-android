// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.files

import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import de.studapp2.open.R
import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.repository.FileRepository
import de.studapp2.open.core.repository.SessionStateRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.jsonapi.withoutProblemNotices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.koin.core.context.GlobalContext
import org.koin.core.parameter.parametersOf
import java.io.File
import java.io.FileNotFoundException
import java.net.URLConnection

/**
 * Exposes the signed-in institution's Stud.IP course files in the system
 * Files app – the Android pendant to the iOS file-provider extension.
 *
 * Session-bound: [queryRoots] returns no root while signed out. Stud.IP server
 * authority applies – a download only succeeds with a valid bearer token over
 * the org's own HTTPS host.
 *
 * The tree is courses → folders → files, navigated lazily and backed by the
 * same Room cache + JSON:API sync as the in-app browser. The provider is strictly
 * read-only: no create/write/delete flags are advertised.
 */
class StudIpDocumentsProvider : DocumentsProvider() {

    override fun onCreate(): Boolean = true

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val cursor = MatrixCursor(projection ?: DEFAULT_ROOT_PROJECTION)
        val ctx = context ?: return cursor
        val backend = backend() ?: return cursor
        backend.addRoot(cursor, ctx)
        return cursor
    }

    /**
     * Answers from the cache at once. The network refresh of the folder runs in
     * the background (at most once a minute per folder) and tells the Files app
     * to list again when it is done; before, the binder thread blocked on the
     * server for as long as the sync took.
     */
    override fun queryChildDocuments(
        parentDocumentId: String,
        projection: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val cursor = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        val ctx = context ?: return cursor
        val backend = backend() ?: return cursor
        val parent = DocId.parse(parentDocumentId)
        backend.addChildren(cursor, parent)
        val childrenUri = DocumentsContract.buildChildDocumentsUri(documentsAuthority(ctx), parentDocumentId)
        cursor.setNotificationUri(ctx.contentResolver, childrenUri)
        if (backend.needsRefresh(parent) && refreshThrottle.tryAcquire(parentDocumentId)) {
            cursor.extras = Bundle().apply { putBoolean(DocumentsContract.EXTRA_LOADING, true) }
            refreshScope.launch {
                backend.refresh(parent)
                ctx.contentResolver.notifyChange(childrenUri, null)
            }
        }
        return cursor
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        val cursor = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        val ctx = context ?: throw FileNotFoundException()
        val backend = backend() ?: throw FileNotFoundException()
        backend.addDocument(cursor, DocId.parse(documentId), ctx)
        return cursor
    }

    override fun openDocument(
        documentId: String,
        mode: String,
        signal: CancellationSignal?,
    ): ParcelFileDescriptor {
        if (!mode.contains("r") || mode.contains("w")) throw FileNotFoundException("read-only")
        val ctx = context ?: throw FileNotFoundException()
        val backend = backend() ?: throw FileNotFoundException()
        val node = DocId.parse(documentId) as? DocId.FileNode ?: throw FileNotFoundException()
        val file = runUntilCancelled(signal) { backend.download(node, ctx) } ?: throw FileNotFoundException()
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    private val refreshScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshThrottle = RefreshThrottle(REFRESH_INTERVAL_MILLIS)

    /** Resolves the per-call dependencies, or null when signed out / DI not ready. */
    private fun backend(): Backend? {
        val koin = GlobalContext.getOrNull() ?: return null
        val session = runBlocking {
            suspendCatching { koin.get<SessionStateRepository>().currentSession() }.getOrNull()
        } ?: return null
        val params = { parametersOf(session.jsonApiBaseUrl, session.orgId) }
        return Backend(
            session = session,
            courseRepo = koin.get(parameters = params),
            fileRepo = koin.get(parameters = params),
        )
    }
}

/**
 * Stateless worker bound to one resolved [session]. Bridges the suspend
 * repository API onto the synchronous DocumentsProvider contract via
 * [runBlocking] (provider calls already run on a binder thread) – for local
 * cache reads only; network refreshes go through [refresh] in the background.
 * Opening a file still downloads synchronously: the contract wants the bytes.
 */
private class Backend(
    private val session: SessionState,
    private val courseRepo: CourseRepository,
    private val fileRepo: FileRepository,
) {
    private val org = session.orgId

    fun addRoot(cursor: MatrixCursor, ctx: Context) {
        cursor.newRow().apply {
            add(Root.COLUMN_ROOT_ID, ROOT_ID)
            add(Root.COLUMN_DOCUMENT_ID, DocId.Root.encode())
            add(Root.COLUMN_TITLE, ctx.getString(R.string.app_name))
            add(Root.COLUMN_SUMMARY, session.orgDisplayName.ifBlank { null })
            add(Root.COLUMN_FLAGS, Root.FLAG_LOCAL_ONLY)
            add(Root.COLUMN_MIME_TYPES, "*/*")
            add(Root.COLUMN_ICON, R.mipmap.ic_launcher)
        }
    }

    fun addChildren(cursor: MatrixCursor, parent: DocId) {
        when (parent) {
            DocId.Root -> addCourses(cursor)
            is DocId.Course -> addCourseFolders(cursor, parent)
            is DocId.FolderNode -> addFolderChildren(cursor, parent)
            is DocId.FileNode -> Unit // a file leaf has no children
        }
    }

    private fun addCourses(cursor: MatrixCursor) = runBlocking {
        suspendCatching { courseRepo.getAllCourses(org).first() }.getOrDefault(emptyList())
            .forEach { c -> dirRow(cursor, DocId.Course(org, c.id).encode(), c.displayTitle) }
    }

    /** Whether listing [parent] should also ask the server for news. */
    fun needsRefresh(parent: DocId): Boolean = parent is DocId.Course || parent is DocId.FolderNode

    /** Pulls [parent]'s children from the server into the cache; the app itself is not on screen. */
    suspend fun refresh(parent: DocId) = withoutProblemNotices {
        when (parent) {
            is DocId.Course -> suspendCatching { fileRepo.syncCourseRoot(parent.courseId, org) }
            is DocId.FolderNode -> suspendCatching {
                fileRepo.syncFolder(parent.folderId, parent.courseId.ifBlank { null }, org)
            }
            DocId.Root, is DocId.FileNode -> Unit
        }
        Unit
    }

    private fun addCourseFolders(cursor: MatrixCursor, course: DocId.Course) = runBlocking {
        suspendCatching { fileRepo.getCourseRootFolders(course.courseId, org).first() }
            .getOrDefault(emptyList())
            .forEach { f -> dirRow(cursor, DocId.FolderNode(org, course.courseId, f.id).encode(), f.name) }
    }

    private fun addFolderChildren(cursor: MatrixCursor, folder: DocId.FolderNode) = runBlocking {
        suspendCatching { fileRepo.getSubfolders(folder.folderId, org).first() }.getOrDefault(emptyList())
            .forEach { f -> dirRow(cursor, DocId.FolderNode(org, folder.courseId, f.id).encode(), f.name) }
        suspendCatching { fileRepo.getFiles(folder.folderId, org).first() }.getOrDefault(emptyList())
            .forEach { file ->
                fileRow(cursor, DocId.FileNode(org, folder.courseId, folder.folderId, file.id).encode(), file)
            }
    }

    fun addDocument(cursor: MatrixCursor, node: DocId, ctx: Context) {
        when (node) {
            DocId.Root -> dirRow(cursor, node.encode(), ctx.getString(R.string.app_name))
            is DocId.Course -> {
                val name = runBlocking {
                    suspendCatching { courseRepo.getCourseById(node.courseId, org) }.getOrNull()
                }?.displayTitle
                dirRow(cursor, node.encode(), name ?: ctx.getString(R.string.app_name))
            }
            is DocId.FolderNode -> {
                val name = runBlocking {
                    suspendCatching { fileRepo.getFolder(node.folderId, org) }.getOrNull()
                }?.name
                dirRow(cursor, node.encode(), name ?: ctx.getString(R.string.files_app_folder))
            }
            is DocId.FileNode -> {
                val file = runBlocking {
                    suspendCatching { fileRepo.getFileRef(node.fileId, org) }.getOrNull()
                } ?: throw FileNotFoundException()
                fileRow(cursor, node.encode(), file)
            }
        }
    }

    /** Resolves + downloads a file to the cache, returning the readable file or null. */
    suspend fun download(node: DocId.FileNode, ctx: Context): File? {
        val courseId = node.courseId.ifBlank { null }
        val file = suspendCatching { fileRepo.getFileRef(node.fileId, org) }.getOrNull()
            ?: run {
                withoutProblemNotices { suspendCatching { fileRepo.syncFolder(node.folderId, courseId, org) } }
                suspendCatching { fileRepo.getFileRef(node.fileId, org) }.getOrNull()
            }
            ?: return null
        return suspendCatching {
            downloadAtomically(File(ctx.cacheDir, "files_provider"), safeId(node.fileId)) { sink ->
                fileRepo.downloadContent(file) { sink }
            }
        }.getOrNull()
    }

    private fun dirRow(cursor: MatrixCursor, docId: String, name: String) {
        cursor.newRow().apply {
            add(Document.COLUMN_DOCUMENT_ID, docId)
            add(Document.COLUMN_DISPLAY_NAME, name)
            add(Document.COLUMN_MIME_TYPE, Document.MIME_TYPE_DIR)
            add(Document.COLUMN_FLAGS, 0)
        }
    }

    private fun fileRow(cursor: MatrixCursor, docId: String, file: FileRef) {
        cursor.newRow().apply {
            add(Document.COLUMN_DOCUMENT_ID, docId)
            add(Document.COLUMN_DISPLAY_NAME, file.name)
            add(Document.COLUMN_MIME_TYPE, mimeFor(file))
            // Read-only: advertise no write / delete / rename capabilities.
            add(Document.COLUMN_FLAGS, 0)
            add(Document.COLUMN_SIZE, file.size)
            add(Document.COLUMN_LAST_MODIFIED, file.chdate * 1000)
        }
    }
}

private const val ROOT_ID = "studip-files"
private const val REFRESH_INTERVAL_MILLIS = 60_000L

private val DEFAULT_ROOT_PROJECTION = arrayOf(
    Root.COLUMN_ROOT_ID,
    Root.COLUMN_DOCUMENT_ID,
    Root.COLUMN_TITLE,
    Root.COLUMN_SUMMARY,
    Root.COLUMN_FLAGS,
    Root.COLUMN_MIME_TYPES,
    Root.COLUMN_ICON,
)

private val DEFAULT_DOCUMENT_PROJECTION = arrayOf(
    Document.COLUMN_DOCUMENT_ID,
    Document.COLUMN_DISPLAY_NAME,
    Document.COLUMN_MIME_TYPE,
    Document.COLUMN_FLAGS,
    Document.COLUMN_SIZE,
    Document.COLUMN_LAST_MODIFIED,
)

private fun mimeFor(file: FileRef): String = file.mimeType?.takeIf { it.isNotBlank() }
    ?: URLConnection.guessContentTypeFromName(file.name)
    ?: "application/octet-stream"

private fun safeId(raw: String): String = raw.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "file" }
