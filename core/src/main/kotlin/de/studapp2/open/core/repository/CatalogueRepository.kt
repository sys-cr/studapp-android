// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.repository

import de.studapp2.open.core.domain.CatalogueNode
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.Semester

/**
 * Course-catalogue discovery . Read-only, memory-only (no Room persistence
 * of search hits, per privacy constraints). Joining a course is handled separately
 * via the web bridge .
 *
 * Search and browse are both scoped to a semester (`filter[semester]`), mirroring
 * the iOS catalogue: the picker drives which run of the catalogue is shown.
 */
interface CatalogueRepository {
    /** Visible semesters for the org, for the catalogue's semester picker. */
    suspend fun semesters(orgId: String): List<Semester>

    /**
     * Full-text course search (`GET /courses?filter[q]=`), scoped to [semesterId]
     * when non-null. Capped at the top page of results to match the iOS budget.
     */
    suspend fun searchCourses(query: String, orgId: String, semesterId: String?): List<Course>

    /**
     * Visible child nodes of [nodeId] (or the VV-tree root when null), filtered to
     * `visible`, sorted alphabetically, and pruned of branches that hold zero
     * courses for [semesterId]. Nodes whose course count cannot be determined are
     * kept (a flaky probe must never hide a real branch).
     */
    suspend fun childNodes(nodeId: String?, semesterId: String?): List<CatalogueNode>

    /** Courses directly assigned to a VV-tree node, scoped to [semesterId]. */
    suspend fun coursesAtNode(nodeId: String, orgId: String, semesterId: String?): List<Course>
}
