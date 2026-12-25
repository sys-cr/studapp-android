// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.sync

import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.jsonapi.JsonApiException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Collects the outcome of the best-effort branches of one aggregated fetch. A
 * failing branch yields no items and never aborts the others, but it marks the
 * batch as incomplete so nothing is deleted and the stamp stays put. Safe to use
 * from parallel per-course pulls.
 */
class BranchOutcome {
    private val failed = AtomicBoolean(false)
    private val rejected = AtomicBoolean(false)
    private val stoppedEarly = AtomicBoolean(false)

    /** Whether a branch so far was refused because of the `updated_since` filter. */
    val deltaRejected: Boolean get() = rejected.get()

    /** Records that a branch ended before it had seen the whole collection. */
    fun markStoppedEarly() = stoppedEarly.set(true)

    /**
     * Runs one branch. With [tolerateAbsence] a 403/404 counts as an empty,
     * successful branch (a route the instance does not offer or a course the
     * user may not read).
     */
    suspend fun <T> pull(tolerateAbsence: Boolean = true, block: suspend () -> List<T>): List<T> {
        val result = suspendCatching { block() }
        return result.getOrElse { error ->
            if (!(tolerateAbsence && error.isAbsentRoute())) {
                failed.set(true)
                if (error.isUpdatedSinceRejection()) rejected.set(true)
            }
            emptyList()
        }
    }

    fun <T> batch(items: List<T>): SyncBatch<T> = SyncBatch(items, failed.get(), rejected.get(), stoppedEarly.get())
}

/**
 * Runs [fetch] for one course; empty when the site refuses it for this course
 * or does not have it (403/404), such as a switched-off file area.
 */
internal suspend fun <T> emptyIfAbsent(fetch: suspend () -> List<T>): List<T> =
    suspendCatching { fetch() }.getOrElse { if (it.isAbsentRoute()) emptyList() else throw it }

private fun Throwable.isAbsentRoute(): Boolean {
    val status = (this as? JsonApiException)?.httpStatus
    return status == HTTP_FORBIDDEN || status == HTTP_NOT_FOUND
}

/**
 * Stud.IP answers an unsupported filter with a 400 naming it. A 400 without a
 * readable error body is treated the same way: dropping the filter is the only
 * way such a request can succeed.
 */
internal fun Throwable.isUpdatedSinceRejection(): Boolean {
    if (this !is JsonApiException || httpStatus != HTTP_BAD_REQUEST) return false
    if (errors.isEmpty()) return true
    return errors.any { e ->
        listOfNotNull(e.title, e.detail, e.code).any { it.contains(UPDATED_SINCE, ignoreCase = true) }
    }
}

private const val UPDATED_SINCE = "updated_since"
private const val HTTP_BAD_REQUEST = 400
private const val HTTP_FORBIDDEN = 403
private const val HTTP_NOT_FOUND = 404
