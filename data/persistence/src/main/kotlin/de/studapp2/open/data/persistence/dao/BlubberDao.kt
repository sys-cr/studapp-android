// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import de.studapp2.open.data.persistence.entity.BlubberCommentEntity
import de.studapp2.open.data.persistence.entity.BlubberOutboxEntity
import de.studapp2.open.data.persistence.entity.BlubberThreadEntity
import kotlinx.coroutines.flow.Flow

/** Cached chat channels of one institution plus their client-only columns. */
@Dao
interface BlubberThreadDao {
    @Query(
        "SELECT * FROM blubber_threads WHERE orgId = :orgId " +
            "ORDER BY latestActivity IS NULL, latestActivity DESC, name ASC",
    )
    fun observeForOrg(orgId: String): Flow<List<BlubberThreadEntity>>

    @Query(
        "SELECT * FROM blubber_threads WHERE orgId = :orgId " +
            "ORDER BY latestActivity IS NULL, latestActivity DESC, name ASC",
    )
    suspend fun getForOrg(orgId: String): List<BlubberThreadEntity>

    @Query("SELECT * FROM blubber_threads WHERE id = :id AND orgId = :orgId LIMIT 1")
    suspend fun getById(id: String, orgId: String): BlubberThreadEntity?

    @Query(
        "SELECT * FROM blubber_threads WHERE orgId = :orgId AND contextType = 'course' " +
            "AND contextId = :courseId LIMIT 1",
    )
    suspend fun getForCourse(courseId: String, orgId: String): BlubberThreadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<BlubberThreadEntity>)

    @Query("UPDATE blubber_threads SET localVisitedAt = :visitedAt WHERE id = :id AND orgId = :orgId")
    suspend fun setLocalVisitedAt(visitedAt: Long, id: String, orgId: String)

    @Query("UPDATE blubber_threads SET syncStateJson = :json WHERE id = :id AND orgId = :orgId")
    suspend fun setSyncState(json: String, id: String, orgId: String)

    @Query("DELETE FROM blubber_threads WHERE id = :id AND orgId = :orgId")
    suspend fun delete(id: String, orgId: String)

    @Query("DELETE FROM blubber_threads WHERE orgId = :orgId AND id NOT IN (:keepIds)")
    suspend fun deleteNotIn(orgId: String, keepIds: List<String>)

    @Query("DELETE FROM blubber_threads WHERE orgId = :orgId")
    suspend fun deleteAllForOrg(orgId: String)

    @Query(
        "DELETE FROM blubber_comments WHERE orgId = :orgId " +
            "AND threadId NOT IN (SELECT id FROM blubber_threads WHERE orgId = :orgId)",
    )
    suspend fun deleteOrphanedComments(orgId: String)

    @Query(
        "DELETE FROM blubber_outbox WHERE orgId = :orgId " +
            "AND threadId NOT IN (SELECT id FROM blubber_threads WHERE orgId = :orgId)",
    )
    suspend fun deleteOrphanedOutbox(orgId: String)

    /** Drops the messages, also the unsent ones, whose channel is no longer stored. */
    @Transaction
    suspend fun deleteOrphans(orgId: String) {
        deleteOrphanedComments(orgId)
        deleteOrphanedOutbox(orgId)
    }

    /** Drops a channel with its messages. */
    @Transaction
    suspend fun deleteWithMessages(id: String, orgId: String) {
        delete(id, orgId)
        deleteOrphans(orgId)
    }

    /**
     * Writes channels from the server while keeping the read marker and the
     * sync state of rows that already exist – a refresh only carries server
     * fields, and dropping the local ones would reopen every read channel.
     */
    @Transaction
    suspend fun upsertKeepingLocalState(fresh: List<BlubberThreadEntity>) {
        if (fresh.isEmpty()) return
        val stored = getForOrg(fresh.first().orgId).associateBy { it.id }
        insertAll(
            fresh.map { entity ->
                val existing = stored[entity.id] ?: return@map entity
                entity.copy(localVisitedAt = existing.localVisitedAt, syncStateJson = existing.syncStateJson)
            },
        )
    }

    /** Applies a complete list fetch: upsert what came back, drop the rest with their messages. */
    @Transaction
    suspend fun reconcile(orgId: String, fresh: List<BlubberThreadEntity>) {
        upsertKeepingLocalState(fresh)
        deleteNotIn(orgId, fresh.map { it.id })
        deleteOrphans(orgId)
    }
}

/** Cached messages, read in windows rather than whole channels. */
@Dao
interface BlubberCommentDao {
    @Query(
        "SELECT * FROM blubber_comments WHERE orgId = :orgId AND threadId = :threadId " +
            "AND (:before IS NULL OR mkdate < :before) ORDER BY mkdate DESC, id DESC LIMIT :limit",
    )
    suspend fun window(threadId: String, orgId: String, before: Long?, limit: Int): List<BlubberCommentEntity>

    @Query(
        "SELECT * FROM blubber_comments WHERE orgId = :orgId AND threadId = :threadId " +
            "ORDER BY mkdate ASC, id ASC",
    )
    suspend fun getAllInThread(threadId: String, orgId: String): List<BlubberCommentEntity>

    @Query("SELECT COUNT(*) FROM blubber_comments WHERE orgId = :orgId AND threadId = :threadId")
    suspend fun countInThread(threadId: String, orgId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<BlubberCommentEntity>)

    @Query("DELETE FROM blubber_comments WHERE orgId = :orgId AND id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>, orgId: String)

    @Query("DELETE FROM blubber_comments WHERE orgId = :orgId AND threadId = :threadId")
    suspend fun deleteAllInThread(threadId: String, orgId: String)

    @Query("DELETE FROM blubber_comments WHERE orgId = :orgId")
    suspend fun deleteAllForOrg(orgId: String)
}

/** Messages waiting to be delivered; they survive an app restart. */
@Dao
interface BlubberOutboxDao {
    @Query("SELECT * FROM blubber_outbox WHERE orgId = :orgId ORDER BY createdAt ASC")
    suspend fun getForOrg(orgId: String): List<BlubberOutboxEntity>

    @Query("SELECT * FROM blubber_outbox WHERE orgId = :orgId AND threadId = :threadId ORDER BY createdAt ASC")
    suspend fun getForThread(threadId: String, orgId: String): List<BlubberOutboxEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: BlubberOutboxEntity)

    /** The number of rows changed: 0 when the item is gone. */
    @Update
    suspend fun update(item: BlubberOutboxEntity): Int

    @Query("DELETE FROM blubber_outbox WHERE id = :id AND orgId = :orgId")
    suspend fun delete(id: String, orgId: String)

    @Query("DELETE FROM blubber_outbox WHERE orgId = :orgId")
    suspend fun deleteAllForOrg(orgId: String)
}
