// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import de.studapp2.open.data.persistence.entity.ScheduleSlotEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduleDao {
    @Query(
        "SELECT * FROM schedule_slots WHERE orgId = :orgId AND semesterId = :semesterId " +
            "ORDER BY weekday ASC, startMinutes ASC",
    )
    fun getSlots(orgId: String, semesterId: String): Flow<List<ScheduleSlotEntity>>

    /** Every stored slot of the org across semesters – the data export. */
    @Query("SELECT * FROM schedule_slots WHERE orgId = :orgId ORDER BY semesterId, weekday ASC, startMinutes ASC")
    suspend fun getAllSlots(orgId: String): List<ScheduleSlotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ScheduleSlotEntity>)

    @Query("DELETE FROM schedule_slots WHERE orgId = :orgId AND semesterId = :semesterId")
    suspend fun deleteSemester(orgId: String, semesterId: String)

    /** Atomic reconcile of one semester; other semesters stay untouched. */
    @Transaction
    suspend fun replaceSemester(orgId: String, semesterId: String, fresh: List<ScheduleSlotEntity>) {
        deleteSemester(orgId, semesterId)
        insertAll(fresh)
    }
}
