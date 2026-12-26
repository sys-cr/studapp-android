// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import java.io.IOException

/** Top-level JSON:API response envelope. */
@Serializable
data class JsonApiResponse<T>(
    val data: T? = null,
    val included: List<JsonApiResourceObject>? = null,
    val meta: JsonObject? = null,
    val links: JsonApiLinks? = null,
    val errors: List<JsonApiErrorObject>? = null,
)

@Serializable
data class JsonApiResourceObject(
    val id: String,
    val type: String,
    val attributes: JsonObject? = null,
    val relationships: JsonObject? = null,
    val meta: JsonObject? = null,
    val links: JsonApiLinks? = null,
)

@Serializable
data class JsonApiLinks(
    val self: String? = null,
    val next: String? = null,
    val prev: String? = null,
    val first: String? = null,
    val last: String? = null,
)

@Serializable
data class JsonApiErrorObject(
    val status: String? = null,
    val code: String? = null,
    val title: String? = null,
    val detail: String? = null,
    val source: JsonObject? = null,
    // The app-connect error reference (10 hex characters): the random token the
    // plugin also wrote to its error log, so a reported problem can be found
    // there again. Only present for an error of the plugin's own `error`
    // category; anonymous and random, so safe to show and to log.
    val id: String? = null,
)

/**
 * A failed app call worth reporting: a server error, or a plugin answer that
 * says the app sent something wrong. Carries what the person can hand to
 * support, nothing device- or person-bound: the HTTP status, the app-connect
 * code if the plugin named one, and the log reference if the plugin set one.
 */
data class JsonApiServerProblem(
    val status: Int,
    val code: String?,
    val reference: String?,
)

/** Typed JSON:API error thrown as an exception. */
data class JsonApiException(
    val httpStatus: Int,
    val errors: List<JsonApiErrorObject>,
) : Exception(safeMessage(httpStatus, errors)) {
    /** Whether the server may have done what was asked all the same: it failed or ran out of time on the way. */
    val leavesOutcomeOpen: Boolean get() = httpStatus >= SERVER_ERROR || httpStatus == REQUEST_TIMEOUT

    companion object {
        private const val REQUEST_TIMEOUT = 408
        private const val SERVER_ERROR = 500

        // The server-supplied `title` / `detail` can echo submitted input
        // (e.g. a 422 quoting a message subject), so they must NOT ride
        // along in the exception message – that string lands in logs and
        // stacktraces. Build a safe diagnostic from status / code / source
        // field-pointers only (data minimisation). The full text stays
        // reachable via `errors` for explicitly private logging.
        private fun safeMessage(httpStatus: Int, errors: List<JsonApiErrorObject>): String {
            val first = errors.firstOrNull()
            val parts = buildList {
                add("status=$httpStatus")
                first?.code?.takeIf { it.isNotBlank() }?.let { add("code=$it") }
                first?.source?.let { add("source=$it") }
                if (first?.title?.isNotBlank() == true) add("hasTitle=true")
                if (first?.detail?.isNotBlank() == true) add("hasDetail=true")
            }
            return "JSON:API error ${parts.joinToString(" ")}"
        }
    }
}

/**
 * A 2xx whose body is not the JSON:API document it should be: empty, cut off,
 * or a page from something between the app and Stud.IP (a captive portal).
 *
 * An [IOException] on purpose: like a dropped connection it carries no usable
 * answer, and every caller already treats an IOException as "no answer, keep
 * the local state". Only the type of the underlying failure is kept – its
 * message quotes the body, which can hold personal data and must not reach a
 * log or stack trace.
 */
class UnreadableResponseException(
    val httpStatus: Int,
    cause: Throwable? = null,
) : IOException("Unreadable response status=$httpStatus" + cause?.let { " (${it::class.simpleName})" }.orEmpty())

/** A document read by [JsonApiClient.fetchBoundedDocument]. */
sealed interface BoundedDocument {
    /** `304`: the entity tag still matches. */
    data object NotModified : BoundedDocument

    /** The document, with its entity tag if the instance sent one. */
    data class Body(val document: JsonObject, val etag: String?) : BoundedDocument
}

/** A body above the caller's limit; refused like an unreadable answer, never kept. */
class ResponseTooLargeException(val httpStatus: Int) : IOException("Response too large status=$httpStatus")

/**
 * The answer came from another address than the one asked – a followed
 * redirect, typically to the web login page. Not a transport problem: the
 * session is not valid for this request, so no older state may stand in.
 */
class RedirectedResponseException(val httpStatus: Int) : IOException("Redirected response status=$httpStatus")

/** A list goes on, but its next page cannot be fetched; what arrived is not the whole list. */
class IncompleteListException(reason: String) : IOException("Incomplete list: $reason")
