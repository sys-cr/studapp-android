// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.repository

import de.studapp2.open.core.domain.Organization
import kotlinx.coroutines.flow.Flow

/** The organizations (Stud.IP sites) the user connected to. */
interface OrganizationRepository {
    /** Observes the known organizations. */
    fun getOrganizations(): Flow<List<Organization>>

    /** Updates the known organizations from their sources, keeping the last good state on failure. */
    suspend fun refreshOrganizations()

    /** Returns the organization with [id], or null when unknown. */
    suspend fun getOrganizationById(id: String): Organization?

    /** Stores [organization] (replacing one with the same id) with the entity tag of its source. */
    suspend fun save(organization: Organization, etag: String?)

    /** Forgets the organization with [id]. */
    suspend fun delete(id: String)
}
