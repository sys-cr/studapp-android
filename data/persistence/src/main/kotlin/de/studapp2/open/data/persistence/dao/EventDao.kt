// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import de.studapp2.open.data.persistence.entity.EventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface EventDao {
    /**
     * Events overlapping `[from, until]`: one that has started but not ended is
     * included, so a lecture 10:15–11:45 is listed at 10:30 (a
     * `start >= from` filter would drop it). Same rule as
     * [de.studapp2.open.core.domain.Event.overlaps].
     */
    @Query(
        "SELECT * FROM events WHERE orgId = :orgId AND \"end\" >= :from AND start <= :until ORDER BY start ASC",
    )
    fun getInRange(from: Long, until: Long, orgId: String): Flow<List<EventEntity>>

    @Query("SELECT * FROM events WHERE courseId = :courseId AND orgId = :orgId ORDER BY start ASC")
    fun getByCourse(courseId: String, orgId: String): Flow<List<EventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<EventEntity>)

    @Query("DELETE FROM events WHERE orgId = :orgId")
    suspend fun deleteAllForOrg(orgId: String)

    /** Replaces the event snapshot for an org so server-side deletions propagate. */
    @Transaction
    suspend fun reconcile(orgId: String, fresh: List<EventEntity>) {
        deleteAllForOrg(orgId)
        if (fresh.isNotEmpty()) insertAll(fresh)
    }
}
