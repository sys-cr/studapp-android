// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.sync.forum

import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * JSON:API body of a reply, under its name and never anonymous. [parentId] is
 * the quoted posting. Built through the serializer, so no text can break out.
 */
internal fun replyPayload(discussionId: String, parentId: String?, content: String): String = buildJsonObject {
    putJsonObject("data") {
        put("type", "forum-postings")
        putJsonObject("attributes") {
            put("content", content)
            put("anonymous", false)
        }
        putJsonObject("relationships") {
            putToOne("discussion", "forum-discussions", discussionId)
            if (parentId != null) putToOne("posting", "forum-postings", parentId)
        }
    }
}.toString()

/** JSON:API body of a reaction to a posting. */
internal fun reactionPayload(postingId: String, emoji: String): String = buildJsonObject {
    putJsonObject("data") {
        put("type", "forum-posting-reactions")
        putJsonObject("attributes") { put("emoji", emoji) }
        putJsonObject("relationships") { putToOne("posting", "forum-postings", postingId) }
    }
}.toString()

private fun JsonObjectBuilder.putToOne(name: String, type: String, id: String) {
    putJsonObject(name) {
        putJsonObject("data") {
            put("type", type)
            put("id", id)
        }
    }
}
