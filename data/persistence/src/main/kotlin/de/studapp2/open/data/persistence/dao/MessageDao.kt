// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import de.studapp2.open.data.persistence.entity.MessageEntity
import kotlinx.coroutines.flow.Flow

/** SQL condition: the sender is not hidden on this device ("hide this person"). */
private const val NOT_HIDDEN =
    "(senderId IS NULL OR senderId NOT IN (SELECT authorId FROM hidden_authors WHERE orgId = :orgId))"

@Dao
interface MessageDao {
    /** Newest [limit] messages of the org (`-1` for all). */
    @Query("SELECT * FROM messages WHERE orgId = :orgId ORDER BY mkdate DESC LIMIT :limit")
    fun getInbox(orgId: String, limit: Int): Flow<List<MessageEntity>>

    /**
     * Newest [limit] unread messages. Sent messages are stored read, so these are
     * received ones; messages from people hidden on this device are left out.
     */
    @Query(
        "SELECT * FROM messages WHERE orgId = :orgId AND isRead = 0 AND $NOT_HIDDEN " +
            "ORDER BY mkdate DESC LIMIT :limit",
    )
    fun getUnread(orgId: String, limit: Int): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE id = :id AND orgId = :orgId LIMIT 1")
    fun getById(id: String, orgId: String): Flow<MessageEntity?>

    /** Number of unread messages, without those from people hidden on this device. */
    @Query("SELECT COUNT(*) FROM messages WHERE orgId = :orgId AND isRead = 0 AND $NOT_HIDDEN")
    fun getUnreadCount(orgId: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<MessageEntity>)

    @Query("UPDATE messages SET isRead = 1 WHERE id = :id AND orgId = :orgId")
    suspend fun markRead(id: String, orgId: String)

    @Query("SELECT id FROM messages WHERE orgId = :orgId AND isRead = 0")
    suspend fun getUnreadIds(orgId: String): List<String>

    /** Every cached id, to recognise a page that carries nothing new. */
    @Query("SELECT id FROM messages WHERE orgId = :orgId")
    suspend fun getAllIds(orgId: String): List<String>

    @Query("UPDATE messages SET isRead = 1 WHERE orgId = :orgId")
    suspend fun markAllRead(orgId: String)

    @Query("DELETE FROM messages WHERE orgId = :orgId")
    suspend fun deleteAllForOrg(orgId: String)

    /** Replaces the inbox snapshot for an org (server is authoritative for read state). */
    @Transaction
    suspend fun reconcile(orgId: String, fresh: List<MessageEntity>) {
        deleteAllForOrg(orgId)
        if (fresh.isNotEmpty()) insertAll(fresh)
    }
}
