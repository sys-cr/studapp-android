// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence

import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberContextType
import de.studapp2.open.core.domain.blubber.BlubberMarkup
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.data.jsonapi.JsonApiResourceObject
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Maps a `blubber-threads` resource to a chat channel, or null when the type
 * does not match. The course or institute reference arrives as the `context`
 * relationship, the server-side unread count as meta on the `comments`
 * relationship.
 */
fun JsonApiResourceObject.toBlubberThread(orgId: String): BlubberThread? {
    if (type != "blubber-threads") return null
    val attrs = attributes ?: return null
    return BlubberThread(
        id = id,
        orgId = orgId,
        contextType = BlubberContextType.fromWire(jsonStr(attrs["context-type"])),
        contextId = relId("context"),
        name = jsonStr(attrs["name"]).orEmpty(),
        bodyHtml = BlubberMarkup.body(jsonStr(attrs["content-html"])),
        isCommentable = attrs["is-commentable"]?.jsonPrimitive?.booleanOrNull ?: false,
        isWritable = attrs["is-writable"]?.jsonPrimitive?.booleanOrNull ?: false,
        isFollowed = attrs["is-followed"]?.jsonPrimitive?.booleanOrNull ?: false,
        latestActivity = BlubberThread.latestActivityOrNull(
            attrs["latest-activity"]?.jsonPrimitive?.let(::epochSeconds),
        ),
        mkdate = attrs["mkdate"]?.jsonPrimitive?.let(::epochSeconds) ?: 0L,
        chdate = attrs["chdate"]?.jsonPrimitive?.let(::epochSeconds) ?: 0L,
        serverUnseenCount = unseenComments(),
    )
}

/**
 * True for a private channel that [userId] opened with [message] and that
 * nobody else takes part in. False when the server leaves any of that open.
 * Whether it holds messages has to be asked separately: Stud.IP reports the
 * current time as the latest activity of a channel without any.
 */
fun JsonApiResourceObject.isOwnPrivateChat(userId: String, message: String): Boolean =
    toBlubberThread(orgId = "")?.contextType == BlubberContextType.PRIVATE &&
        relId("author") == userId &&
        relIds("mentions") == listOf(userId) &&
        jsonStr(attributes?.get("content"))?.trim() == message.trim()

/**
 * Maps a `blubber-comments` resource to a message, or null when the type does
 * not match. [threadId] is the channel the request was made for; a resource
 * that names its own channel wins. Author name and avatar come from the
 * included `users` resources, collected with [blubberAuthors].
 */
fun JsonApiResourceObject.toBlubberComment(
    orgId: String,
    threadId: String,
    authors: Map<String, BlubberAuthor> = emptyMap(),
): BlubberComment? {
    if (type != "blubber-comments") return null
    val attrs = attributes ?: return null
    val authorId = relId("author")
    val author = authorId?.let { authors[it] }
    val body = BlubberMarkup.body(jsonStr(attrs["content-html"])).orEmpty()
    return BlubberComment(
        id = id,
        orgId = orgId,
        threadId = relId("thread") ?: threadId,
        authorId = authorId,
        authorName = author?.name,
        bodyHtml = body,
        bodyPlain = BlubberMarkup.plainText(body),
        contentRaw = jsonStr(attrs["content"]).orEmpty(),
        isWritable = attrs["is-writable"]?.jsonPrimitive?.booleanOrNull ?: false,
        mkdate = attrs["mkdate"]?.jsonPrimitive?.let(::epochSeconds) ?: 0L,
        chdate = attrs["chdate"]?.jsonPrimitive?.let(::epochSeconds) ?: 0L,
        authorAvatarUrl = author?.avatarUrl,
    )
}

/**
 * Display name and avatar of a message author.
 *
 * @property name Formatted name as Stud.IP renders it.
 * @property avatarUrl Avatar URL, if the instance provides one.
 */
data class BlubberAuthor(val name: String?, val avatarUrl: String?)

/** The `users` resources of a document, keyed by id. */
fun blubberAuthors(included: List<JsonApiResourceObject>): Map<String, BlubberAuthor> {
    val users = included.filter { it.type == "users" }
    return users.associate { resource ->
        resource.id to BlubberAuthor(
            name = resource.userDisplayName(),
            avatarUrl = resolveAvatarUrl(resource.attributes ?: JsonObject(emptyMap()), resource.meta),
        )
    }
}

/** `relationships.comments.meta.unseen-comments`, if the instance reports it. */
private fun JsonApiResourceObject.unseenComments(): Int? {
    val comments = relationships?.get("comments") as? JsonObject ?: return null
    val meta = comments["meta"] as? JsonObject ?: return null
    val raw = meta["unseen-comments"]?.jsonPrimitive ?: return null
    return raw.longOrNull?.toInt() ?: raw.content.toIntOrNull()
}
