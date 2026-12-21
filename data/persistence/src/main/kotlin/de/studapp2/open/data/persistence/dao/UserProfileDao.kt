// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import de.studapp2.open.data.persistence.entity.UserProfileEntity

/** The stored profile of the signed-in person, per site. */
@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profile WHERE orgId = :orgId")
    suspend fun get(orgId: String): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: UserProfileEntity)
}
