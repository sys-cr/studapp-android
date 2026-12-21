// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import de.studapp2.open.data.persistence.entity.HiddenAuthorEntity
import kotlinx.coroutines.flow.Flow

/** People hidden on this device, per institution. */
@Dao
interface HiddenAuthorDao {
    @Query("SELECT * FROM hidden_authors WHERE orgId = :orgId ORDER BY hiddenAt DESC, name ASC")
    fun observe(orgId: String): Flow<List<HiddenAuthorEntity>>

    @Query("SELECT * FROM hidden_authors WHERE orgId = :orgId ORDER BY hiddenAt DESC, name ASC")
    suspend fun getAll(orgId: String): List<HiddenAuthorEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(author: HiddenAuthorEntity)

    @Query("DELETE FROM hidden_authors WHERE orgId = :orgId AND authorId = :authorId")
    suspend fun delete(authorId: String, orgId: String)
}
