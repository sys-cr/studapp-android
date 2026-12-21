// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.entity

import androidx.room.Entity
import de.studapp2.open.core.domain.HiddenAuthor

/**
 * A person hidden on this device. Key `(orgId, authorId)`. Kept in the same
 * database as the content it filters, so the sign-out wipe takes it along.
 */
@Entity(tableName = "hidden_authors", primaryKeys = ["orgId", "authorId"])
data class HiddenAuthorEntity(
    val orgId: String,
    val authorId: String,
    val name: String,
    val hiddenAt: Long,
) {
    fun toDomain() = HiddenAuthor(orgId = orgId, authorId = authorId, name = name, hiddenAt = hiddenAt)

    companion object {
        fun from(a: HiddenAuthor) = HiddenAuthorEntity(
            orgId = a.orgId,
            authorId = a.authorId,
            name = a.name,
            hiddenAt = a.hiddenAt,
        )
    }
}
