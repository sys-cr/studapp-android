// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import de.studapp2.open.data.persistence.entity.OrganizationEntity
import kotlinx.coroutines.flow.Flow

/** The confirmed sites and their discovery snapshots. */
@Dao
interface OrganizationDao {
    @Query("SELECT * FROM organization ORDER BY id")
    fun observeAll(): Flow<List<OrganizationEntity>>

    @Query("SELECT * FROM organization ORDER BY id")
    suspend fun getAll(): List<OrganizationEntity>

    @Query("SELECT * FROM organization WHERE id = :id")
    suspend fun get(id: String): OrganizationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(organization: OrganizationEntity)

    /** Replaces a stored site; does nothing when it is gone, e.g. since a sign-out. */
    @Update
    suspend fun update(organization: OrganizationEntity)

    @Query("DELETE FROM organization WHERE id = :id")
    suspend fun delete(id: String)
}
