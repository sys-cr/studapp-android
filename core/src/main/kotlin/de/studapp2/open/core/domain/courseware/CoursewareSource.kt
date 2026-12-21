// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.domain.supportsFeature

/** Whether a site offers Courseware to the app at all. */
object CoursewareCapability {
    /** The feature id in the app-connect registry (a plain flag, contract version 1). */
    const val FEATURE_KEY = "courseware"

    /**
     * The JSON:API routes the feature reads, as the instance's route listing
     * (`GET /discovery`) names them. Without any of them the feature stays hidden.
     */
    val REQUIRED_ROUTES: Set<String> = setOf(
        "GET /courses/{id}/courseware-units",
        "GET /courseware-structural-elements/{id}",
        "GET /courseware-structural-elements/{id}/descendants",
    )

    /** True when the registry reports `courseware`; without it the app sends no Courseware request. */
    fun isEnabled(organization: Organization?): Boolean = organization?.supportsFeature(FEATURE_KEY) == true
}

/** Why a Courseware request brought no usable answer. */
enum class CoursewareFailure {
    /** No connection, a timeout or a broken transfer. */
    Offline,

    /** A server error (`5xx`), or `429` once the retries are spent. */
    Server,

    /** A `2xx` the app refused: not the expected document, too large, a page from something in between. */
    Rejected,

    /** `401` after the token refresh, or a redirect away from the JSON:API (a login page). */
    Unauthorized,

    /** `403`: the person may not (or no longer) read it. */
    Forbidden,

    /** `404`: it does not exist (any more). */
    NotFound,

    /** Any other answer the app cannot use. */
    Other,
    ;

    /** Only these may fall back to what this session loaded before. */
    val allowsStale: Boolean get() = this == Offline || this == Server || this == Rejected

    /** These remove what this session loaded before. */
    val withdrawsAccess: Boolean get() = this == Forbidden || this == NotFound
}

/** A failed Courseware request; the message names the failure only, never content. */
class CoursewareException(
    val failure: CoursewareFailure,
    cause: Throwable? = null,
) : Exception("Courseware request failed: $failure", cause)

/** Metadata of a file named in a block (`GET /file-refs/{id}`). */
data class CoursewareFileInfo(
    val id: String,
    val name: String,
    val mimeType: String?,
    val size: Long,
    val changedAt: Long,
    val isDownloadable: Boolean,
)

/** The answer to a conditional tree request. */
sealed interface CoursewareTreeAnswer {
    /** `304`: the tree the session holds is still current. */
    data object NotModified : CoursewareTreeAnswer

    /** A new tree; [etag] revalidates it next time, null when it cannot be revalidated. */
    data class Changed(val tree: CoursewareTree, val etag: String?) : CoursewareTreeAnswer
}

/**
 * The JSON:API reads of the feature. Every method throws
 * [CoursewareException] for an answer it cannot use; ids are validated by
 * the caller and again here, and go into the path as single segments.
 */
interface CoursewareSource {
    /** The instance's routes as `METHOD /pattern`, or null when the listing cannot be read. */
    suspend fun routes(): Set<String>?

    /** The readable units of [courseId] with their root pages. */
    suspend fun units(courseId: String): List<CoursewareUnit>

    /** The page tree of [unit]; with [etag] asked conditionally. */
    suspend fun tree(unit: CoursewareUnit, etag: String?): CoursewareTreeAnswer

    /** One page with its sections and blocks, in one request. */
    suspend fun page(elementId: String): CoursewarePage

    /** Metadata of the file [fileId]. */
    suspend fun file(fileId: String): CoursewareFileInfo
}
