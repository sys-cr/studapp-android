// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

/**
 * Hands out one [JsonApiClient] per `(baseUrl, orgId)` instead of one per
 * injection site.
 *
 * Every repository injects a client, so a per-injection factory gave a cold
 * start ten-odd clients – each with its own Ktor engine and connection pool,
 * and each re-resolving `/users/me` for the per-user collections. Sharing the
 * instance collapses both; it is the Android counterpart to iOS sharing
 * one hardened `URLSession` across its clients.
 *
 * [clear] must run on logout: a client carries the resolved user id and a
 * token provider bound to its org, so a second account signing in on the same
 * instance would otherwise inherit the previous user's id.
 */
class JsonApiClientProvider(private val build: (baseUrl: String, orgId: String) -> JsonApiClient) {
    private val clients = HashMap<Pair<String, String>, JsonApiClient>()

    /** The shared client for this org, created on first use. */
    fun client(baseUrl: String, orgId: String): JsonApiClient = synchronized(clients) {
        clients.getOrPut(baseUrl to orgId) { build(baseUrl, orgId) }
    }

    /** The clock offset a client of [orgId] measured ([JsonApiClient.measuredClockOffset]). */
    fun clockOffset(orgId: String): Long? = synchronized(clients) {
        clients.filterKeys { (_, id) -> id == orgId }.values.firstNotNullOfOrNull { it.measuredClockOffset }
    }

    /** Drops every cached client. Call on logout / account switch. */
    fun clear() = synchronized(clients) { clients.clear() }
}
