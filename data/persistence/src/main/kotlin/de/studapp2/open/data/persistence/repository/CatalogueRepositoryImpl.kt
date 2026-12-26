// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.CatalogueNode
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.core.repository.CatalogueRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.persistence.toCatalogueNode
import de.studapp2.open.data.persistence.toCourseEntity
import de.studapp2.open.data.persistence.toSemesterEntity
import de.studapp2.open.data.persistence.value
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.intOrNull
import java.net.URLEncoder

class CatalogueRepositoryImpl(private val jsonApiClient: JsonApiClient) : CatalogueRepository {

    override suspend fun semesters(orgId: String): List<Semester> = suspendCatching {
        // Paged, the oldest first: the current semester may be on a later page.
        val all = mutableListOf<Semester>()
        jsonApiClient.paginate("/semesters") { res -> res.toSemesterEntity(orgId)?.toDomain() }
            .collect { all.addAll(it) }
        all.filter { it.visible }
    }.getOrDefault(emptyList())

    override suspend fun searchCourses(query: String, orgId: String, semesterId: String?): List<Course> {
        val q = query.trim()
        // Stud.IP's CoursesIndex enforces a 3-char minimum and rejects
        // `filter[search]` ("Filter parameter search is not allowed.") – the
        // allowed params are `q`, `fields`, `semester`. Search by title, lecturer
        // or course number, matching iOS.
        if (q.length < 3) return emptyList()
        val params = buildMap {
            put("filter[q]", q)
            put("filter[fields]", "title_lecturer_number")
            if (semesterId != null) put("filter[semester]", semesterId)
        }
        val out = mutableListOf<Course>()
        jsonApiClient.paginate(
            "/courses",
            extraParams = params,
        ) { res -> res.toCourseEntity(orgId, semesterId = semesterId)?.toDomain() }
            .take(MAX_PAGES) // page cap; refined below to the iOS RESULT_CAP
            .collect { out.addAll(it) }
        // Offset paging over a changing result set repeats rows at page seams; a
        // repeated id crashes the keyed result list.
        return out.distinctBy { it.id }.take(RESULT_CAP)
    }

    override suspend fun childNodes(nodeId: String?, semesterId: String?): List<CatalogueNode> {
        val node = nodeId ?: ROOT_NODE_ID
        // This endpoint is NOT paginated and rejects `page[limit]` with a
        // 400 ("Page parameter limit is not allowed."), so it uses the single-GET
        // fetchList rather than paginate. A genuine load failure is NOT swallowed –
        // it propagates so the VM can show an error+retry instead of a false-empty.
        val raw = jsonApiClient.fetchList("/tree-node/${encodeSegment(node)}/children") { res ->
            res.toCatalogueNode()
        }
        // Visible-only + alphabetic order, matching iOS (study-area browse filters
        // `visible` and sorts case-insensitively before display).
        val visible = raw.filter { it.visible }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        return pruneEmptyBranches(visible, semesterId)
    }

    /** The first page, whose default size on the server is [RESULT_CAP]. */
    override suspend fun coursesAtNode(nodeId: String, orgId: String, semesterId: String?): List<Course> =
        jsonApiClient.fetchList(
            "/tree-node/${encodeSegment(nodeId)}/courses",
            extraParams = if (semesterId != null) mapOf("filter[semester]" to semesterId) else emptyMap(),
        ) { res ->
            res.toCourseEntity(orgId, semesterId = semesterId)?.toDomain()
        }.take(RESULT_CAP)

    /**
     * Drops branches with zero courses for the active semester. Probes
     * `GET /tree-node/<id>/courseinfo` (a plain `{ "courses": N }` body) in
     * parallel, capped at [PRUNE_CONCURRENCY] in-flight requests. A node whose
     * count cannot be determined (transport flake, missing endpoint) is kept –
     * a failed probe must never hide a real branch. Mirrors the iOS prune pass.
     */
    private suspend fun pruneEmptyBranches(nodes: List<CatalogueNode>, semesterId: String?): List<CatalogueNode> {
        if (nodes.isEmpty()) return nodes
        // Probe all nodes in parallel, capped at PRUNE_CONCURRENCY in-flight
        // requests via a semaphore (mirrors the per-course aggregation pattern).
        val counts: Map<String, Int?> = coroutineScope {
            val gate = Semaphore(PRUNE_CONCURRENCY)
            nodes.map { node ->
                async { node.id to gate.withPermit { fetchCourseCount(node.id, semesterId) } }
            }.awaitAll().toMap()
        }
        return nodes.filter { node ->
            // Keep on unknown count; hide on confirmed zero.
            when (val count = counts[node.id]) {
                null -> true
                else -> count > 0
            }
        }
    }

    /** Reads `{ "courses": N }` for a tree node, or null if it can't be read. */
    private suspend fun fetchCourseCount(treeNodeId: String, semesterId: String?): Int? = suspendCatching {
        val params = if (semesterId != null) mapOf("filter[semester]" to semesterId) else emptyMap()
        jsonApiClient
            .getJsonObject("/tree-node/${encodeSegment(treeNodeId)}/courseinfo", params)
            ?.value("courses")?.intOrNull
    }.getOrNull()

    /** Percent-encodes a tree-node id for use as a path segment (JVM-portable). */
    private fun encodeSegment(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private companion object {
        // VV-tree root: the study-area tree root node ("classname_id" form).
        const val ROOT_NODE_ID = "StudipStudyArea_root"

        /** Visible-result cap, matching the iOS top-page budget. */
        const val RESULT_CAP = 30

        /** Upper page bound for paginated search before the RESULT_CAP applies. */
        const val MAX_PAGES = 2

        /** Max in-flight courseinfo probes during the prune pass (mirrors iOS). */
        const val PRUNE_CONCURRENCY = 6
    }
}
