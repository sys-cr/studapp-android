// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import de.studapp2.open.data.persistence.entity.MensaCanteenEntity
import de.studapp2.open.data.persistence.entity.MensaDayEntity

/** Cached canteen plans and names. */
@Dao
interface MensaDao {
    @Query("SELECT * FROM mensa_days WHERE orgId = :orgId AND canteenId = :canteenId AND date IN (:dates)")
    suspend fun days(orgId: String, canteenId: Int, dates: List<String>): List<MensaDayEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDays(days: List<MensaDayEntity>)

    @Query("DELETE FROM mensa_days WHERE date < :from OR date > :until")
    suspend fun pruneDays(from: String, until: String)

    @Query("SELECT * FROM mensa_canteens WHERE orgId = :orgId AND canteenId IN (:canteenIds)")
    suspend fun canteens(orgId: String, canteenIds: List<Int>): List<MensaCanteenEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCanteen(canteen: MensaCanteenEntity)
}
