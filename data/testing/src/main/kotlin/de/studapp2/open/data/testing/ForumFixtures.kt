// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.testing

import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.jsonapi.JsonApiResourceObject
import de.studapp2.open.data.jsonapi.RateLimitRetry
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

/** The recorded forum answers under `contract/forum`, with made-up ids and names. */
object ForumFixtures {
    const val COURSE = "c0000000000000000000000000000001"
    const val DISCUSSION = "d0000000000000000000000000000001"
    const val AUTHOR = "a0000000000000000000000000000001"
    const val FIRST_POSTING = "b0000000000000000000000000000001"
    const val SECOND_POSTING = "b0000000000000000000000000000002"

    const val COURSE_DISCUSSIONS = "course-discussions.json"
    const val DISCUSSION_POSTINGS = "discussion-postings.json"
    const val POSTING_CREATED = "posting-created.json"
    const val REACTION_CREATED = "reaction-created.json"

    private val json = Json { ignoreUnknownKeys = true }

    /** The document as text. */
    fun text(name: String): String =
        checkNotNull(ForumFixtures::class.java.classLoader?.getResource("contract/forum/$name")) { "no fixture $name" }
            .readText()

    /** The document's primary resources. */
    fun data(name: String): List<JsonApiResourceObject> = resources(name, "data")

    /** The document's `included` resources. */
    fun included(name: String): List<JsonApiResourceObject> = resources(name, "included")

    /** A real client over [handler], so status checks and decoding are those of production. */
    fun client(handler: MockRequestHandler): JsonApiClient = JsonApiClient(
        baseUrl = "https://studip.example.org/jsonapi.php/v1",
        tokenProvider = { "token" },
        httpClient = HttpClient(MockEngine(handler)) { install(ContentNegotiation) { json(json) } },
        rateLimitRetry = RateLimitRetry(delay = { }),
    )

    private fun resources(name: String, member: String): List<JsonApiResourceObject> {
        val found: JsonElement? = (json.parseToJsonElement(text(name)) as JsonObject)[member]
        return when (found) {
            null -> emptyList()
            is JsonArray -> json.decodeFromJsonElement(found)
            else -> listOf(json.decodeFromJsonElement(found))
        }
    }
}
