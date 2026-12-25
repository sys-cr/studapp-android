// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.repository

import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.Folder
import de.studapp2.open.core.domain.OpenedFileRecord
import de.studapp2.open.core.domain.UploadDocument
import kotlinx.coroutines.flow.Flow
import java.io.OutputStream

/**
 * Sentinel course id for the user's **personal** file area ("Meine Dateien"),
 * whose root comes from `users/{id}/folders` rather than `courses/{id}/folders`.
 * Reuses the course-scoped folder cache + browser under this synthetic id.
 */
const val PERSONAL_FILES_COURSE_ID = "__me__"

/**
 * Read/sync contract for the Stud.IP file system, mirroring the iOS file browser.
 * The tree is navigated lazily: a course exposes root folders, each folder exposes
 * subfolders + file-refs, fetched on demand and cached in Room.
 */
interface FileRepository {
    /** Pulls the user's personal root folders (`GET /users/{id}/folders`) into the cache; throws when that fails. */
    suspend fun syncUserRoot(orgId: String)

    /** Top-level folders of a course. */
    fun getCourseRootFolders(courseId: String, orgId: String): Flow<List<Folder>>

    /** Subfolders of a folder. */
    fun getSubfolders(parentFolderId: String, orgId: String): Flow<List<Folder>>

    /** Files directly inside a folder. */
    fun getFiles(folderId: String, orgId: String): Flow<List<FileRef>>

    /** Most recently changed cached files for the home "Recent files" widget. */
    fun getRecentFiles(orgId: String, limit: Int): Flow<List<FileRef>>

    // ── Recent-files overview sections (mirror iOS: opened/provided/uploaded/personal) ──

    /** Records that a file was just opened, for the "opened" section. */
    suspend fun recordFileOpen(fileId: String, orgId: String)

    /** Files the user has opened, most-recently-opened first. */
    fun openedFiles(orgId: String, limit: Int): Flow<List<FileRef>>

    /** The full opened-files trail with its stamps, for the data export. */
    suspend fun openedFileTrail(orgId: String): List<OpenedFileRecord>

    /** Course files provided to the user (not their own uploads, not personal). */
    fun providedFiles(orgId: String, userId: String?, limit: Int): Flow<List<FileRef>>

    /** Files uploaded by the current user ([userId] = the resolved `/users/me` id). */
    fun uploadedByMeFiles(orgId: String, userId: String, limit: Int): Flow<List<FileRef>>

    /** Files in the user's personal folder. */
    fun personalFiles(orgId: String, limit: Int): Flow<List<FileRef>>

    /** All cached files of a course (across its folders) – Files-root preview. */
    fun getCourseFiles(courseId: String, orgId: String): Flow<List<FileRef>>

    /**
     * Syncs a course's root folders **and** the files inside each, so the
     * Files-root per-course preview has data. More work than [syncCourseRoot]
     * (one extra fetch per root folder) – call it lazily, on expand. Throws when
     * that fails.
     */
    suspend fun syncCourseFilesPreview(courseId: String, orgId: String, force: Boolean = false)

    /** Every cached folder of the org, for the data export. */
    suspend fun allFolders(orgId: String): List<Folder>

    /** Every cached file entry (metadata, not content) of the org, for the data export. */
    suspend fun allFiles(orgId: String): List<FileRef>

    /** Single cached folder by id, or null when not yet cached. */
    suspend fun getFolder(id: String, orgId: String): Folder?

    /** Single cached file by id, or null when not yet cached. */
    suspend fun getFileRef(id: String, orgId: String): FileRef?

    /** Pulls a course's root folders (`GET /courses/{id}/folders`) into the cache. */
    suspend fun syncCourseRoot(courseId: String, orgId: String)

    /** Pulls a folder's subfolders + file-refs into the cache. */
    suspend fun syncFolder(folderId: String, courseId: String?, orgId: String)

    /**
     * Downloads the content of [file] over the authenticated HTTPS content route
     * and streams it into the sink returned by [openSink], which receives a
     * sanitised file name. The sink is opened off the main thread and closed
     * here. Returns false when the file is not downloadable or the transfer fails.
     */
    suspend fun downloadContent(file: FileRef, openSink: (fileName: String) -> OutputStream): Boolean

    /**
     * Uploads [document] into [folderId]. Returns true on success and refreshes
     * the folder cache so the new file appears. The document is read off the
     * main thread and streamed rather than buffered.
     */
    suspend fun uploadFile(
        folderId: String,
        courseId: String?,
        document: UploadDocument,
        orgId: String,
    ): Boolean
}
