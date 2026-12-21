// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * The confirmed site: the last valid discovery answer of its instance.
 *
 * @property id Site id – the host, plus `:port` for the local test server.
 * @property snapshot The site record ([de.studapp2.open.core.domain.Organization]) as JSON.
 * @property etag Entity tag of the answer, sent as `If-None-Match` on the next refresh.
 * @property fetchedAt Epoch millis of the answer.
 */
@Entity(tableName = "organization")
data class OrganizationEntity(
    @PrimaryKey val id: String,
    val snapshot: String,
    val etag: String?,
    val fetchedAt: Long,
)
