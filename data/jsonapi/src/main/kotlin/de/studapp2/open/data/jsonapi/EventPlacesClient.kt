// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import de.studapp2.open.core.domain.EventPlace
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * Reads the places of course dates from the app-connect route the site's
 * discovery names (`GET <route>?filter[ids]=a,b`, relative to the JSON:API
 * base). Plain JSON, not JSON:API:
 * `{"data":[{"dateId":…,"places":[{"name":…,"coordinates":{"lat":…,"lon":…},"link":…}]}]}`.
 * Dates the person may not see are simply missing from the answer.
 */
class EventPlacesClient(private val client: JsonApiClient) {

    /**
     * Places of [dateIds] by date id, asked in batches of [BATCH_SIZE]. A batch
     * the site does not answer (404 on an older plugin, an error, a body that
     * is not the contract) contributes nothing.
     */
    suspend fun places(route: String, dateIds: List<String>): Map<String, List<EventPlace>> =
        dateIds.distinct().chunked(BATCH_SIZE).fold(emptyMap()) { result, batch ->
            val body = client.getJsonObject("/$route", mapOf("filter[ids]" to batch.joinToString(",")))
            result + (body?.let(::decode).orEmpty())
        }

    internal companion object {
        /** Most date ids per request, as the route accepts them. */
        const val BATCH_SIZE = 50

        /** Entries without a date id and places without a name are skipped. */
        fun decode(body: JsonObject): Map<String, List<EventPlace>> {
            val entries = body["data"] as? JsonArray ?: return emptyMap()
            return entries.mapNotNull { it as? JsonObject }.mapNotNull { entry ->
                val dateId = entry.string("dateId") ?: return@mapNotNull null
                val places = (entry["places"] as? JsonArray).orEmpty().mapNotNull { raw ->
                    val place = raw as? JsonObject ?: return@mapNotNull null
                    val coordinates = place["coordinates"] as? JsonObject
                    EventPlace.of(
                        name = place.string("name"),
                        latitude = coordinates?.number("lat"),
                        longitude = coordinates?.number("lon"),
                        link = place.string("link"),
                    )
                }
                dateId to places
            }.toMap()
        }

        private fun JsonObject.string(key: String): String? =
            (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

        private fun JsonObject.number(key: String): Double? =
            (get(key) as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
    }
}
