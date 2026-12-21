// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.sync.blubber

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * JSON:API body for a new message. Built through the serializer rather than
 * string interpolation, so the message text cannot break out of the payload.
 */
internal fun blubberCommentPayload(content: String): String = buildJsonObject {
    putJsonObject("data") {
        put("type", "blubber-comments")
        putJsonObject("attributes") { put("content", content) }
    }
}.toString()

/** JSON:API body for a new private chat, which is created with its first message. */
internal fun blubberThreadPayload(contextType: String, content: String): String = buildJsonObject {
    putJsonObject("data") {
        put("type", "blubber-threads")
        putJsonObject("attributes") {
            put("context-type", contextType)
            put("content", content)
        }
    }
}.toString()
