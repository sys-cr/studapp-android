// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.repository

import de.studapp2.open.core.domain.Semester
import kotlinx.coroutines.flow.Flow

/** Cached access to the semesters of an organization. */
interface SemesterRepository {
    /** Observes the cached semesters that are not hidden. */
    fun getVisibleSemesters(orgId: String): Flow<List<Semester>>

    /** Fetches the semester list from the server into the cache. */
    suspend fun syncSemesters(orgId: String)
}
