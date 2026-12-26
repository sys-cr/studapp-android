// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import de.studapp2.open.data.persistence.entity.AnnouncementEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AnnouncementDao {
    /**
     * Newest [limit] announcements of the org (`-1` for all) that are still
     * within their publication window. Stud.IP keeps serving news long past
     * their end date, so the cache holds them and every list query hides
     * them; [getById] deliberately does not, so an open detail or a deep
     * link still resolves.
     */
    @Query(
        "SELECT * FROM announcements WHERE orgId = :orgId " +
            "AND (expire IS NULL OR expire > :nowSeconds) ORDER BY mkdate DESC LIMIT :limit",
    )
    fun getAll(orgId: String, limit: Int, nowSeconds: Long): Flow<List<AnnouncementEntity>>

    /** Every cached announcement, expired ones included (data export). */
    @Query("SELECT * FROM announcements WHERE orgId = :orgId ORDER BY mkdate DESC")
    suspend fun getAllStored(orgId: String): List<AnnouncementEntity>

    @Query("SELECT * FROM announcements WHERE id = :id AND orgId = :orgId LIMIT 1")
    fun getById(id: String, orgId: String): Flow<AnnouncementEntity?>

    /** One-shot read of a cached announcement, for write paths that merge into it. */
    @Query("SELECT * FROM announcements WHERE id = :id AND orgId = :orgId LIMIT 1")
    suspend fun findById(id: String, orgId: String): AnnouncementEntity?

    /** Drops one announcement after the server deleted it or reported it gone. */
    @Query("DELETE FROM announcements WHERE id = :id AND orgId = :orgId")
    suspend fun deleteById(id: String, orgId: String)

    /** Newest [limit] unread announcements still within their publication window. */
    @Query(
        "SELECT * FROM announcements WHERE orgId = :orgId AND isRead = 0 " +
            "AND (expire IS NULL OR expire > :nowSeconds) ORDER BY mkdate DESC LIMIT :limit",
    )
    fun getUnread(orgId: String, limit: Int, nowSeconds: Long): Flow<List<AnnouncementEntity>>

    /** Counts only what the lists show, so the badge cannot outrun them. */
    @Query(
        "SELECT COUNT(*) FROM announcements WHERE orgId = :orgId AND isRead = 0 " +
            "AND (expire IS NULL OR expire > :nowSeconds)",
    )
    fun getUnreadCount(orgId: String, nowSeconds: Long): Flow<Int>

    @Query(
        "SELECT * FROM announcements WHERE courseId = :courseId AND orgId = :orgId " +
            "AND (expire IS NULL OR expire > :nowSeconds) ORDER BY mkdate DESC",
    )
    fun getByCourse(courseId: String, orgId: String, nowSeconds: Long): Flow<List<AnnouncementEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<AnnouncementEntity>)

    @Query("UPDATE announcements SET isRead = 1 WHERE id = :id")
    suspend fun markRead(id: String)

    @Query("UPDATE announcements SET isRead = 1 WHERE orgId = :orgId AND id IN (:ids)")
    suspend fun markReadBulk(orgId: String, ids: List<String>)

    @Query("SELECT id FROM announcements WHERE orgId = :orgId AND isRead = 1")
    suspend fun getReadIds(orgId: String): List<String>

    @Query("DELETE FROM announcements WHERE orgId = :orgId AND id NOT IN (:keepIds)")
    suspend fun deleteNotIn(orgId: String, keepIds: List<String>)

    @Query("DELETE FROM announcements WHERE orgId = :orgId")
    suspend fun deleteAllForOrg(orgId: String)

    @Query("DELETE FROM announcements WHERE orgId = :orgId AND courseId = :courseId AND id NOT IN (:keepIds)")
    suspend fun deleteForCourseNotIn(courseId: String, orgId: String, keepIds: List<String>)

    @Query("DELETE FROM announcements WHERE orgId = :orgId AND courseId = :courseId")
    suspend fun deleteAllForCourse(courseId: String, orgId: String)

    /**
     * Reconciles the cache with a fresh server snapshot: drops rows no longer on
     * the server, upserts the fresh set, and re-applies the locally-tracked read
     * state (which a plain REPLACE would otherwise reset).
     */
    @Transaction
    suspend fun reconcile(orgId: String, fresh: List<AnnouncementEntity>) {
        val freshIds = fresh.map { it.id }
        val previouslyRead = getReadIds(orgId)
        if (freshIds.isEmpty()) {
            deleteAllForOrg(orgId)
            return
        }
        deleteNotIn(orgId, freshIds)
        insertAll(fresh)
        val stillRead = previouslyRead.filter { it in freshIds }
        if (stillRead.isNotEmpty()) markReadBulk(orgId, stillRead)
    }

    /**
     * Upserts without deleting anything (delta or incomplete fetch), keeping the
     * locally-tracked read state a plain REPLACE would reset.
     */
    @Transaction
    suspend fun upsertPreservingRead(orgId: String, fresh: List<AnnouncementEntity>) {
        if (fresh.isEmpty()) return
        val freshIds = fresh.map { it.id }.toSet()
        val stillRead = getReadIds(orgId).filter { it in freshIds }
        insertAll(fresh)
        if (stillRead.isNotEmpty()) markReadBulk(orgId, stillRead)
    }

    /**
     * Course-scoped [reconcile]: replaces only the rows bound to [courseId] with
     * the fresh server snapshot, preserving the locally-tracked read state.
     */
    @Transaction
    suspend fun reconcileCourse(courseId: String, orgId: String, fresh: List<AnnouncementEntity>) {
        val freshIds = fresh.map { it.id }
        val previouslyRead = getReadIds(orgId)
        if (freshIds.isEmpty()) {
            deleteAllForCourse(courseId, orgId)
            return
        }
        deleteForCourseNotIn(courseId, orgId, freshIds)
        insertAll(fresh)
        val stillRead = previouslyRead.filter { it in freshIds }
        if (stillRead.isNotEmpty()) markReadBulk(orgId, stillRead)
    }
}
