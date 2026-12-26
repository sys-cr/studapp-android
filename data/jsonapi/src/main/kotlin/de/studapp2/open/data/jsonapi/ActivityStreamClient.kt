// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import de.studapp2.open.core.domain.Activity
import de.studapp2.open.core.util.suspendCatching
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.OffsetDateTime

/**
 * Reads the Stud.IP **activity stream** – the denormalized "what's new" feed – as
 * the cheap source for new-content detection. One indexed delta query
 * (`filter[start]`/`filter[end]`) over all of the user's courses; explicitly NOT
 * the inperformant per-course-per-tool "Meine Veranstaltungen" icon path.
 *
 * Fail-soft: any error, missing endpoint (404) or unreadable answer → `null`, so
 * a background poll never crashes and can ask for the same span again.
 */
class ActivityStreamClient(private val jsonApiClient: JsonApiClient) {

    /** The server's time, which the spans of [newSince] are measured in. */
    suspend fun serverNow(): Long = System.currentTimeMillis() / 1000 + jsonApiClient.serverClockOffset()

    /**
     * New activities in `[sinceEpochSeconds, nowEpochSeconds]` across the
     * authenticated user's courses, without the user's own actions. Resolves the
     * user id via `/users/me` first (the stream route needs the real id, not the
     * literal "me"). `null` when the site gave no usable answer, which is not
     * the same as nothing new.
     */
    suspend fun newSince(sinceEpochSeconds: Long, nowEpochSeconds: Long, limit: Int = 50): List<Activity>? {
        val userId = jsonApiClient.currentUserId() ?: return null

        val obj = suspendCatching {
            jsonApiClient.getJsonObject(
                "/users/$userId/activitystream",
                mapOf(
                    "filter[start]" to sinceEpochSeconds.toString(),
                    "filter[end]" to nowEpochSeconds.toString(),
                    "page[limit]" to limit.toString(),
                ),
            )
        }.getOrNull() ?: return null

        val data = obj["data"]?.let { runCatching { it.jsonArray }.getOrNull() } ?: return null

        return data.mapNotNull { element ->
            runCatching {
                val o = element.jsonObject
                val id = o["id"]?.jsonPrimitive?.contentOrNull ?: return@runCatching null
                val attrs = o["attributes"]?.jsonObject
                val relationships = o["relationships"]?.jsonObject
                val ctxData = relationships
                    ?.get("context")?.jsonObject
                    ?.get("data")?.jsonObject
                // Only a person is a `users` actor; the system and anonymous actors are not.
                val actorData = relationships?.get("actor")?.jsonObject?.get("data")?.jsonObject
                val actorId = if (actorData?.get("type")?.jsonPrimitive?.contentOrNull == "users") {
                    actorData["id"]?.jsonPrimitive?.contentOrNull
                } else {
                    null
                }
                val courseId = if (ctxData?.get("type")?.jsonPrimitive?.contentOrNull == "courses") {
                    ctxData["id"]?.jsonPrimitive?.contentOrNull
                } else {
                    null
                }
                Activity(
                    id = id,
                    courseId = courseId,
                    title = attrs?.get("title")?.jsonPrimitive?.contentOrNull,
                    content = attrs?.get("content")?.jsonPrimitive?.contentOrNull,
                    activityType = attrs?.get("activity-type")?.jsonPrimitive?.contentOrNull,
                    verb = attrs?.get("verb")?.jsonPrimitive?.contentOrNull,
                    mkdate = parseEpoch(attrs?.get("mkdate")?.jsonPrimitive?.contentOrNull),
                    actorId = actorId,
                )
            }.getOrNull()
        }
            // What the user did themselves is not news to them.
            .filter { it.actorId != userId }
    }

    /** Parses the ISO-8601 `mkdate` (Stud.IP emits `date('c', …)`, with offset) to epoch seconds. */
    private fun parseEpoch(iso: String?): Long = iso?.let {
        runCatching { OffsetDateTime.parse(it).toEpochSecond() }.getOrNull()
    } ?: 0L
}
