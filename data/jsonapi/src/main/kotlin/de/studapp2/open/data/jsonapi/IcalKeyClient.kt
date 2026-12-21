// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import de.studapp2.open.core.domain.IcalKeyAnswer
import de.studapp2.open.core.domain.IcalSubscription
import de.studapp2.open.core.util.suspendCatching
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The calendar key of the signed-in person, from the app-connect route the
 * site's discovery names (`app-connect/me/ical-key`). Plain JSON, not
 * JSON:API: `{"data":{"key":"k3v9…","subscribeUrl":"webcal://…","active":true}}`.
 *
 * The `GET` creates a key where none exists, which is why it is sent when the
 * person asks for the subscription and not when a screen opens.
 */
class IcalKeyClient(private val client: JsonApiClient) {

    /**
     * The person's key. [IcalKeyAnswer.TooManyNewKeys] when the site refuses
     * to make another one for now (`429`, sent once: its limit runs for the
     * hour), [IcalKeyAnswer.SwitchedOff] for a `404` that says the plugin or
     * the feature is off ([AppConnectErrors.isRouteGone]),
     * [IcalKeyAnswer.Unavailable] when it does not answer otherwise (401, 403
     * `app-connect-wrong-client`, an error) or the body is not the contract.
     */
    suspend fun subscription(route: String): IcalKeyAnswer {
        val answer = client.getJsonObjectOnce("/$route")
        return when {
            answer.status == HttpStatusCode.TooManyRequests.value -> IcalKeyAnswer.TooManyNewKeys
            answer.status == HttpStatusCode.NotFound.value &&
                AppConnectErrors.isRouteGone(answer.status, answer.errorCode) -> IcalKeyAnswer.SwitchedOff
            else -> answer.body?.let(::decode)?.let(IcalKeyAnswer::Key) ?: IcalKeyAnswer.Unavailable
        }
    }

    /** Drops the key; `false` when the route refused or did not answer. */
    suspend fun reset(route: String): Boolean =
        suspendCatching { client.delete("/$route") }.isSuccess

    internal companion object {
        fun decode(body: JsonObject): IcalSubscription? {
            val data = body["data"] as? JsonObject ?: return null
            val key = data.string("key")?.takeIf { it.isNotEmpty() } ?: return null
            // Only a webcal address is taken; anything else in that field would
            // send the calendar app somewhere the app never meant it to go.
            val subscribeUrl = data.string("subscribeUrl")
                ?.takeIf { it.startsWith(WEBCAL_PREFIX, ignoreCase = true) && it.length > WEBCAL_PREFIX.length }
            return IcalSubscription(key = key, subscribeUrl = subscribeUrl)
        }

        private const val WEBCAL_PREFIX = "webcal://"

        private fun JsonObject.string(name: String): String? =
            (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content
    }
}
