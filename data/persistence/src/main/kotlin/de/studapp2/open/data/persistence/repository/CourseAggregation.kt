// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.jsonapi.JsonApiClient
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Shared building blocks for "global feed + per-course feed" aggregation. Both
 * announcements (`courses/{id}/news`) and events (`courses/{id}/events`) need the
 * same shape – most Stud.IP content is course-bound, so a global-feed-only sync
 * leaves those surfaces near-empty. Mirrors the iOS sync services.
 */

/** Default parallel per-course pulls; gentle on Stud.IP keep-alive (mirrors iOS). */
internal const val AGGREGATION_CONCURRENCY = 6

/** All course ids the user is enrolled in, across every semester (no filter). */
internal suspend fun JsonApiClient.enrolledCourseIds(userId: String): List<String> {
    val ids = mutableListOf<String>()
    paginate("/users/$userId/courses") { res -> if (res.type == "courses") res.id else null }
        .collect { ids.addAll(it) }
    return ids
}

/**
 * Runs [pull] for each of [courseIds] in parallel, capped at [concurrency].
 * Best-effort: a failing course yields an empty list and never tanks the rest.
 * Returns the flattened result.
 */
internal suspend fun <T> aggregatePerCourse(
    courseIds: List<String>,
    concurrency: Int = AGGREGATION_CONCURRENCY,
    pull: suspend (courseId: String) -> List<T>,
): List<T> = coroutineScope {
    val gate = Semaphore(concurrency)
    courseIds.map { id ->
        async { gate.withPermit { suspendCatching { pull(id) }.getOrDefault(emptyList()) } }
    }.awaitAll().flatten()
}
