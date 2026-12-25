// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.ScheduleSlot
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.core.repository.ScheduleRepository
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.persistence.dao.ScheduleDao
import de.studapp2.open.data.persistence.entity.ScheduleSlotEntity
import de.studapp2.open.data.persistence.toScheduleSlotEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.IOException

class ScheduleRepositoryImpl(
    private val dao: ScheduleDao,
    private val jsonApiClient: JsonApiClient,
) : ScheduleRepository {

    override fun getSlots(orgId: String, semesterId: String): Flow<List<ScheduleSlot>> = dao
        .getSlots(orgId, semesterId)
        .map { entities -> entities.map(ScheduleSlotEntity::toDomain) }

    override suspend fun allSlots(orgId: String): List<ScheduleSlot> =
        dao.getAllSlots(orgId).map(ScheduleSlotEntity::toDomain)

    override suspend fun syncSchedule(orgId: String, semester: Semester) {
        val userId = jsonApiClient.currentUserId() ?: throw IOException("user id not resolved")
        // The schedule endpoint is NOT paginated and rejects `page[limit]` with a
        // 400 ("Page parameter limit is not allowed."), so use the single-GET
        // fetchList instead of paginate. The response is heterogeneous: course
        // `seminar-cycle-dates` of the semester plus the user's personal
        // `schedule-entries`, which carry no semester and come with every one.
        // `filter[timestamp]` picks the semester whose span contains it; the
        // midpoint is safely inside even when begin/end are day-rounded.
        val timestamp = semester.begin + (semester.end - semester.begin) / 2
        val fresh = jsonApiClient.fetchList(
            "/users/$userId/schedule",
            extraParams = mapOf("filter[timestamp]" to timestamp.toString()),
        ) { res -> res.toScheduleSlotEntity(orgId, semester.id) }
        // Reference data: reconcile the semester wholesale so removed slots disappear.
        dao.replaceSemester(orgId, semester.id, fresh)
    }
}
