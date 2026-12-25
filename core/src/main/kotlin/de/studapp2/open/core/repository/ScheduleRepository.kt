// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.repository

import de.studapp2.open.core.domain.ScheduleSlot
import de.studapp2.open.core.domain.Semester
import kotlinx.coroutines.flow.Flow

/** Read/sync contract for the weekly timetable, mirroring the iOS schedule service. */
interface ScheduleRepository {
    /** Recurring weekly slots of one semester, ordered by weekday then start time. */
    fun getSlots(orgId: String, semesterId: String): Flow<List<ScheduleSlot>>

    /** Every stored slot of the org across semesters, for the data export. */
    suspend fun allSlots(orgId: String): List<ScheduleSlot>

    /**
     * Pulls `/users/{id}/schedule` for [semester] into the local cache, replacing
     * only that semester's slots. Throws when that fails.
     */
    suspend fun syncSchedule(orgId: String, semester: Semester)
}
