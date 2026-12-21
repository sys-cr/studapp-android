// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import de.studapp2.open.data.persistence.entity.FileOpenEntity
import de.studapp2.open.data.persistence.entity.FileRefEntity
import de.studapp2.open.data.persistence.entity.FolderEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FileDao {
    /** Top-level folders of a course (parent is null = the course's root level). */
    @Query(
        "SELECT * FROM folders WHERE courseId = :courseId AND parentFolderId IS NULL AND orgId = :orgId " +
            "ORDER BY name ASC",
    )
    fun getCourseRootFolders(courseId: String, orgId: String): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE parentFolderId = :parentId AND orgId = :orgId ORDER BY name ASC")
    fun getSubfolders(parentId: String, orgId: String): Flow<List<FolderEntity>>

    @Query("SELECT * FROM file_refs WHERE folderId = :folderId AND orgId = :orgId ORDER BY name ASC")
    fun getFiles(folderId: String, orgId: String): Flow<List<FileRefEntity>>

    /** One page of the org's cached files in stable id order – the system-search indexer walks these. */
    @Query("SELECT * FROM file_refs WHERE orgId = :orgId ORDER BY id LIMIT :limit OFFSET :offset")
    suspend fun getFilesPage(orgId: String, limit: Int, offset: Int): List<FileRefEntity>

    /** Every cached folder of the org – the data export. */
    @Query("SELECT * FROM folders WHERE orgId = :orgId ORDER BY courseId, name ASC")
    suspend fun getAllFolders(orgId: String): List<FolderEntity>

    /** Every cached file entry of the org – the data export. */
    @Query("SELECT * FROM file_refs WHERE orgId = :orgId ORDER BY courseId, folderId, name ASC")
    suspend fun getAllFiles(orgId: String): List<FileRefEntity>

    /** Most recently changed cached files for the org – home "Recent files" widget. */
    @Query("SELECT * FROM file_refs WHERE orgId = :orgId ORDER BY chdate DESC LIMIT :limit")
    fun getRecentFiles(orgId: String, limit: Int): Flow<List<FileRefEntity>>

    // ── Recent-files overview sections (mirror the iOS RecentFilesSection cases) ──

    /** Records that [fileId] was just opened (for the "opened" section). */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun recordOpen(open: FileOpenEntity)

    /** Files the user has opened, most-recently-opened first. */
    @Query(
        "SELECT f.* FROM file_refs f INNER JOIN file_opens o ON f.id = o.fileId AND f.orgId = o.orgId " +
            "WHERE f.orgId = :orgId ORDER BY o.openedAt DESC LIMIT :limit",
    )
    fun getOpenedFiles(orgId: String, limit: Int): Flow<List<FileRefEntity>>

    /** The opened-files trail with its stamps, newest first (data export). */
    @Query(
        "SELECT f.id AS fileId, f.name AS name, f.mimeType AS mimeType, f.size AS size, " +
            "o.openedAt AS openedAt FROM file_refs f " +
            "INNER JOIN file_opens o ON f.id = o.fileId AND f.orgId = o.orgId " +
            "WHERE f.orgId = :orgId ORDER BY o.openedAt DESC",
    )
    suspend fun getOpenedFileTrail(orgId: String): List<OpenedFileRow>

    /** Course files provided to the user (not their own uploads, not personal). */
    @Query(
        "SELECT * FROM file_refs WHERE orgId = :orgId AND courseId IS NOT NULL AND courseId != :personalCourseId " +
            "AND (ownerId IS NULL OR :userId IS NULL OR ownerId != :userId) ORDER BY chdate DESC LIMIT :limit",
    )
    fun getProvidedFiles(
        orgId: String,
        personalCourseId: String,
        userId: String?,
        limit: Int,
    ): Flow<List<FileRefEntity>>

    /** Files uploaded by the current user. Empty until the user id resolves. */
    @Query("SELECT * FROM file_refs WHERE orgId = :orgId AND ownerId = :userId ORDER BY chdate DESC LIMIT :limit")
    fun getUploadedByMe(orgId: String, userId: String, limit: Int): Flow<List<FileRefEntity>>

    /** Files in the user's personal folder. */
    @Query(
        "SELECT * FROM file_refs WHERE orgId = :orgId AND courseId = :personalCourseId " +
            "ORDER BY chdate DESC LIMIT :limit",
    )
    fun getPersonalFiles(orgId: String, personalCourseId: String, limit: Int): Flow<List<FileRefEntity>>

    /** All cached files of a course (across its folders) – Files-root preview. */
    @Query("SELECT * FROM file_refs WHERE courseId = :courseId AND orgId = :orgId ORDER BY name ASC")
    fun getFilesForCourse(courseId: String, orgId: String): Flow<List<FileRefEntity>>

    /** Single cached folder by id – used by the system Files-app integration. */
    @Query("SELECT * FROM folders WHERE id = :id AND orgId = :orgId LIMIT 1")
    suspend fun getFolderById(id: String, orgId: String): FolderEntity?

    /** Single cached file by id – used by the system Files-app integration. */
    @Query("SELECT * FROM file_refs WHERE id = :id AND orgId = :orgId LIMIT 1")
    suspend fun getFileById(id: String, orgId: String): FileRefEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolders(items: List<FolderEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFiles(items: List<FileRefEntity>)

    @Query("DELETE FROM folders WHERE orgId = :orgId")
    suspend fun deleteAllFolders(orgId: String)

    @Query("DELETE FROM file_refs WHERE orgId = :orgId")
    suspend fun deleteAllFiles(orgId: String)

    @Query("DELETE FROM folders WHERE courseId = :courseId AND orgId = :orgId")
    suspend fun deleteFoldersForCourse(courseId: String, orgId: String)

    @Query("DELETE FROM file_refs WHERE courseId = :courseId AND orgId = :orgId")
    suspend fun deleteFilesForCourse(courseId: String, orgId: String)

    @Query("DELETE FROM folders WHERE courseId = :courseId AND parentFolderId IS NULL AND orgId = :orgId")
    suspend fun deleteCourseRootFolders(courseId: String, orgId: String)

    @Query("DELETE FROM folders WHERE parentFolderId = :parentId AND orgId = :orgId")
    suspend fun deleteSubfolders(parentId: String, orgId: String)

    @Query("DELETE FROM file_refs WHERE folderId = :folderId AND orgId = :orgId")
    suspend fun deleteFilesInFolder(folderId: String, orgId: String)

    /** Reconciles a course's root-level folders with a fresh snapshot. */
    @Transaction
    suspend fun reconcileCourseRoot(courseId: String, orgId: String, fresh: List<FolderEntity>) {
        deleteCourseRootFolders(courseId, orgId)
        if (fresh.isNotEmpty()) insertFolders(fresh)
    }

    /**
     * Replaces a course's whole folder set. `GET /courses/{id}/folders` answers
     * with every folder of the course at every depth, so the answer is the
     * complete truth about its folders and anything else cached for the course
     * is gone from the server.
     */
    @Transaction
    suspend fun reconcileCourseFolders(courseId: String, orgId: String, fresh: List<FolderEntity>) {
        deleteFoldersForCourse(courseId, orgId)
        if (fresh.isNotEmpty()) insertFolders(fresh)
    }

    /** [reconcileCourseFolders] plus the course's files, in one transaction. */
    @Transaction
    suspend fun reconcileCourseTree(
        courseId: String,
        orgId: String,
        folders: List<FolderEntity>,
        files: List<FileRefEntity>,
    ) {
        deleteFoldersForCourse(courseId, orgId)
        deleteFilesForCourse(courseId, orgId)
        if (folders.isNotEmpty()) insertFolders(folders)
        if (files.isNotEmpty()) insertFiles(files)
    }

    /** Reconciles a folder's subfolders and files with a fresh snapshot. */
    @Transaction
    suspend fun reconcileFolder(
        folderId: String,
        orgId: String,
        subfolders: List<FolderEntity>,
        files: List<FileRefEntity>,
    ) {
        deleteSubfolders(folderId, orgId)
        deleteFilesInFolder(folderId, orgId)
        if (subfolders.isNotEmpty()) insertFolders(subfolders)
        if (files.isNotEmpty()) insertFiles(files)
    }
}

/** Projection of a file joined with its local open stamp. */
data class OpenedFileRow(
    val fileId: String,
    val name: String,
    val mimeType: String?,
    val size: Long,
    val openedAt: Long,
)
