// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.Semester
import de.studapp2.open.core.repository.SemesterRepository
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.persistence.dao.SemesterDao
import de.studapp2.open.data.persistence.entity.SemesterEntity
import de.studapp2.open.data.persistence.toSemesterEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SemesterRepositoryImpl(
    private val dao: SemesterDao,
    private val jsonApiClient: JsonApiClient,
) : SemesterRepository {

    override fun getVisibleSemesters(orgId: String): Flow<List<Semester>> = dao.getVisibleForOrg(orgId).map { list ->
        list.map(SemesterEntity::toDomain)
    }

    override suspend fun syncSemesters(orgId: String) {
        val fresh = mutableListOf<SemesterEntity>()
        jsonApiClient.paginate("/semesters") { res -> res.toSemesterEntity(orgId) }
            .collect { fresh.addAll(it) }
        if (fresh.isNotEmpty()) dao.replaceAllForOrg(orgId, fresh)
    }
}
