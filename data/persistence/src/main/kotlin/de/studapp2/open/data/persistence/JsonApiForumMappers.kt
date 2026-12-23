// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence

import de.studapp2.open.core.domain.forum.ForumDiscussion
import de.studapp2.open.core.domain.forum.ForumMarkup
import de.studapp2.open.core.domain.forum.ForumPosting
import de.studapp2.open.core.domain.forum.ForumReaction
import de.studapp2.open.data.jsonapi.JsonApiResourceObject
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Maps a `forum-discussions` resource of [courseId] to a thread, or null when
 * the type does not match. The counts and the last activity arrive as resource
 * meta; [typeNames] come from [forumTypeNames].
 *
 * The `user` relationship is left alone on purpose: it names who started the
 * thread even when the opening posting is anonymous. [known] is the thread as
 * stored before; what the list does not tell carries over from it: who opened
 * the thread (see [ForumDiscussion.authorId]) and the person's own marks.
 */
fun JsonApiResourceObject.toForumDiscussion(
    orgId: String,
    courseId: String,
    typeNames: Map<String, String> = emptyMap(),
    known: ForumDiscussion? = null,
): ForumDiscussion? {
    if (type != "forum-discussions") return null
    val attrs = attributes ?: return null
    return ForumDiscussion(
        id = id,
        orgId = orgId,
        courseId = courseId,
        title = jsonStr(attrs["title"]).orEmpty(),
        isSticky = attrs.flag("sticky"),
        isClosed = jsonStr(attrs["closed-at"]) != null,
        authorId = known?.authorId,
        authorName = known?.authorName,
        typeName = relId("discussion-type")?.let(typeNames::get),
        postingsCount = meta.count("postings-count"),
        unreadCount = meta.count("unread-postings-count"),
        recentActivity = stamp(meta?.get("recent-activity")),
        mkdate = stamp(attrs["mkdate"]) ?: 0L,
        chdate = stamp(attrs["chdate"]) ?: 0L,
        isMine = known?.isMine ?: false,
        isSubscribed = known?.isSubscribed ?: false,
    )
}

/** The topic a `forum-discussions` resource belongs to. */
fun JsonApiResourceObject.forumTopicId(): String? = relId("topic")

/**
 * What the person subscribed to: the id of a thread or a topic, with whether
 * its notifications are on. Null for another type, or without the subject,
 * which only arrives when it was asked for with `include=subject`.
 */
fun JsonApiResourceObject.toForumSubscription(): Pair<String, Boolean>? {
    if (type != "forum-subscriptions") return null
    val subject = relId("subject") ?: return null
    return subject to (jsonStr(attributes?.get("notification-type")) != "none")
}

/**
 * Maps a `forum-postings` resource to a posting, or null when the type does
 * not match. Author name and reactions come from the document's [included]
 * resources.
 *
 * Of an anonymous posting no name is kept, whatever the server sends: it names
 * the author to the author. The id stays only when it is [currentUserId], so
 * the app still knows which posting is the person's own.
 */
fun JsonApiResourceObject.toForumPosting(
    orgId: String,
    discussionId: String,
    currentUserId: String?,
    included: ForumIncluded = ForumIncluded(),
): ForumPosting? {
    if (type != "forum-postings") return null
    val attrs = attributes ?: return null
    val anonymous = attrs.flag("anonymous")
    // An empty id stands in for the author of someone else's anonymous posting.
    val authorId = relId("author")?.takeIf { it.isNotBlank() }
    val body = ForumMarkup.body(jsonStr(attrs["content-html"]))
    return ForumPosting(
        id = id,
        orgId = orgId,
        discussionId = relId("discussion") ?: discussionId,
        parentId = relId("posting"),
        bodyHtml = body,
        bodyPlain = ForumMarkup.plainText(body),
        isAnonymous = anonymous,
        authorId = authorId?.takeIf { !anonymous || it == currentUserId },
        authorName = authorId?.takeIf { !anonymous }?.let(included.authorNames::get),
        reactions = included.reactions[id].orEmpty(),
        mkdate = stamp(attrs["mkdate"]) ?: 0L,
        chdate = stamp(attrs["chdate"]) ?: 0L,
    )
}

/** Maps a `forum-posting-reactions` resource, or null for another type or without an emoji. */
fun JsonApiResourceObject.toForumReaction(): ForumReaction? {
    if (type != "forum-posting-reactions") return null
    val emoji = jsonStr(attributes?.get("emoji")) ?: return null
    return ForumReaction(id = id, emoji = emoji, userId = relId("user"))
}

/**
 * What a page of postings brings along.
 *
 * @property authorNames Display names by person.
 * @property reactions Reactions by posting.
 */
data class ForumIncluded(
    val authorNames: Map<String, String> = emptyMap(),
    val reactions: Map<String, List<ForumReaction>> = emptyMap(),
) {
    companion object {
        /** Sorts the `included` resources of a postings document. */
        fun of(resources: List<JsonApiResourceObject>) = ForumIncluded(
            authorNames = resources.namesOf("forum-members"),
            reactions = resources
                .mapNotNull { resource ->
                    val posting = resource.relId("posting") ?: return@mapNotNull null
                    resource.toForumReaction()?.let { posting to it }
                }
                .groupBy({ it.first }, { it.second }),
        )
    }
}

/** The names of the `forum-discussion-types` in a document, by id. */
fun forumTypeNames(included: List<JsonApiResourceObject>): Map<String, String> =
    included.namesOf("forum-discussion-types")

private fun List<JsonApiResourceObject>.namesOf(type: String): Map<String, String> = filter { it.type == type }
    .mapNotNull { resource -> jsonStr(resource.attributes?.get("name"))?.let { resource.id to it } }
    .toMap()

private fun JsonObject.flag(key: String): Boolean = (this[key] as? JsonPrimitive)?.booleanOrNull ?: false

private fun JsonObject?.count(key: String): Int =
    ((this?.get(key) as? JsonPrimitive)?.intOrNull ?: 0).coerceAtLeast(0)

/** Epoch seconds, or null for a missing, empty or unreadable stamp. */
private fun stamp(element: JsonElement?): Long? {
    val value = (element as? JsonPrimitive)?.takeIf { it !is JsonNull } ?: return null
    return epochSeconds(value).takeIf { it > 0 }
}
