// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/**
 * The person's calendar as the Stud.IP web calendar shows it, from the
 * app-connect route the site's discovery names (`app-connect/user-events`):
 * personal entries, the dates of the courses the person shows in the calendar
 * and their cancelled dates, in the resource shapes of the core route
 * `users/{id}/events` (`calendar-events`, `course-events`). Course dates also
 * carry the person's colour group of the course (`color`, 0–8).
 *
 * One answer covers [WINDOW_SECONDS] from `filter[timestamp]` and is paged by
 * `page[offset]` / `page[limit]` with the total in `meta.page.total`; the
 * plugin sends no `links.next`.
 */
class UserEventsClient(private val client: JsonApiClient) {

    /**
     * Every entry of the window that starts at [startEpochSeconds], all pages.
     * Entries overlapping the window's edges may also come with the
     * neighbouring window; callers key them by id. A refusal is thrown as
     * [JsonApiException].
     */
    suspend fun window(route: String, startEpochSeconds: Long): List<JsonApiResourceObject> {
        val collected = mutableListOf<JsonApiResourceObject>()
        var offset = 0
        repeat(MAX_PAGES) {
            val page = client.fetchListPage(
                "/$route",
                mapOf(
                    "filter[timestamp]" to startEpochSeconds.toString(),
                    "page[offset]" to offset.toString(),
                    "page[limit]" to PAGE_LIMIT.toString(),
                ),
            )
            collected += page.data
            offset += page.data.size
            val total = page.total()
            if (if (total != null) offset >= total else page.data.size < PAGE_LIMIT) return collected
            if (page.data.isEmpty()) throw IncompleteListException("no entries after $offset of $total")
        }
        throw IncompleteListException("more than $MAX_PAGES pages")
    }

    private fun ListPage.total(): Int? =
        (((meta?.get("page") as? JsonObject)?.get("total")) as? JsonPrimitive)?.intOrNull

    companion object {
        /** Length of the window one answer covers, as the plugin defines it. */
        const val WINDOW_SECONDS = 14L * 24 * 3600

        /** Largest `page[limit]` the plugin serves. */
        const val PAGE_LIMIT = 100

        /** Runaway guard for a `meta.page.total` that never comes within reach. */
        private const val MAX_PAGES = 50
    }
}
