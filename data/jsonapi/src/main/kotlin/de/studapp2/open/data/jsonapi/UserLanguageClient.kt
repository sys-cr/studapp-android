// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import de.studapp2.open.core.domain.AppLanguage
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Reads the signed-in person's Stud.IP profile language from the app-connect
 * route the site's discovery names (`GET <route>`, relative to the JSON:API
 * base). Plain JSON, not JSON:API:
 * `{"data":{"language":"en_GB","source":"profile"}}`, where `source` is
 * `profile` or `default` (the site's default language).
 */
class UserLanguageClient(private val client: JsonApiClient) {

    /**
     * The shipped app language for the profile language, or `null` when the
     * site does not answer (401, 404 with the plugin off, an error), the body
     * is not the contract or the language is not one the app ships.
     */
    suspend fun appLanguage(route: String): String? =
        client.getJsonObject("/$route")?.let(::decode)

    internal companion object {
        fun decode(body: JsonObject): String? {
            val data = body["data"] as? JsonObject ?: return null
            val locale = (data["language"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            return AppLanguage.fromStudIpLocale(locale)
        }
    }
}
