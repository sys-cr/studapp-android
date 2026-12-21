// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.HiddenAuthor
import de.studapp2.open.core.repository.HiddenAuthorRepository
import de.studapp2.open.data.persistence.dao.HiddenAuthorDao
import de.studapp2.open.data.persistence.entity.HiddenAuthorEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** [HiddenAuthorRepository] on the `hidden_authors` table. */
class HiddenAuthorRepositoryImpl(private val dao: HiddenAuthorDao) : HiddenAuthorRepository {
    override fun observe(orgId: String): Flow<List<HiddenAuthor>> =
        dao.observe(orgId).map { rows -> rows.map(HiddenAuthorEntity::toDomain) }

    override suspend fun all(orgId: String): List<HiddenAuthor> = dao.getAll(orgId).map(HiddenAuthorEntity::toDomain)

    override suspend fun hide(author: HiddenAuthor) = dao.insert(HiddenAuthorEntity.from(author))

    override suspend fun unhide(authorId: String, orgId: String) = dao.delete(authorId, orgId)
}
