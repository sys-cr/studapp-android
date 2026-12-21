// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import de.studapp2.open.data.persistence.entity.SemesterEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SemesterDao {
    @Query("SELECT * FROM semesters WHERE orgId = :orgId AND visible = 1 ORDER BY begin DESC")
    fun getVisibleForOrg(orgId: String): Flow<List<SemesterEntity>>

    @Query("SELECT * FROM semesters WHERE orgId = :orgId ORDER BY begin DESC")
    suspend fun getAllForOrgOnce(orgId: String): List<SemesterEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<SemesterEntity>)

    @Query("DELETE FROM semesters WHERE orgId = :orgId")
    suspend fun deleteAllForOrg(orgId: String)

    @Transaction
    suspend fun replaceAllForOrg(orgId: String, fresh: List<SemesterEntity>) {
        deleteAllForOrg(orgId)
        insertAll(fresh)
    }
}
