// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.announcements

import de.studapp2.open.core.domain.Announcement

// List logic of the announcements screen, kept out of the composables so it
// can be tested without a UI.

internal data class AnnouncementCluster(
    val id: String,
    val title: String,
    val items: List<Announcement>,
    val isGlobal: Boolean,
)

/**
 * Filters announcements by [query] (already trimmed) across title, body and
 * the course title from [titles]; an empty query keeps everything. The body is
 * HTML, so it is matched as the text a reader sees: a search for "strong" must
 * not find every announcement with bold text. [bodies] holds that text per
 * announcement id (see [searchableBodies]); a missing entry is computed here.
 */
internal fun filterAnnouncements(
    items: List<Announcement>,
    query: String,
    titles: Map<String, String>,
    bodies: Map<String, String> = emptyMap(),
): List<Announcement> {
    if (query.isEmpty()) return items
    return items.filter {
        it.title.contains(query, ignoreCase = true) ||
            (bodies[it.id] ?: visibleText(it.content)).contains(query, ignoreCase = true) ||
            (it.courseId?.let { id -> titles[id] }?.contains(query, ignoreCase = true) == true)
    }
}

/**
 * The reader-visible body text of each announcement, by id. Computed once per
 * list, so typing in the search field does not strip the HTML again on every
 * keystroke.
 */
internal fun searchableBodies(items: List<Announcement>): Map<String, String> =
    items.associate { it.id to visibleText(it.content) }

/**
 * The unread announcements among those [filterAnnouncements] keeps for
 * [query] – the set "mark all as read" acts on.
 */
internal fun unreadInFilter(
    items: List<Announcement>,
    query: String,
    titles: Map<String, String>,
    bodies: Map<String, String> = emptyMap(),
): List<Announcement> = filterAnnouncements(items, query, titles, bodies).filterNot { it.isRead }

/**
 * Groups announcements into a global "Hochschulweit" cluster (no courseId)
 * plus one cluster per course (title from [titles]); within each: unread first,
 * then newest first. Clusters: global on top, then by most-recent post.
 * Mirrors the iOS AnnouncementsView clustering.
 */
internal fun clusterAnnouncements(
    items: List<Announcement>,
    titles: Map<String, String>,
    globalTitle: String,
    unknownTitle: String,
): List<AnnouncementCluster> {
    fun sortInside(list: List<Announcement>) = list.sortedWith(
        compareBy<Announcement> { it.isRead }.thenByDescending { it.mkdate },
    )

    val global = items.filter { it.courseId.isNullOrBlank() }
    val perCourse = items.filter { !it.courseId.isNullOrBlank() }.groupBy { it.courseId!! }

    val result = mutableListOf<AnnouncementCluster>()
    if (global.isNotEmpty()) {
        result += AnnouncementCluster("global", globalTitle, sortInside(global), isGlobal = true)
    }
    perCourse
        .map { (id, list) ->
            AnnouncementCluster("course:$id", titles[id] ?: unknownTitle, sortInside(list), isGlobal = false)
        }
        // Ordered by the newest post in the cluster. The first row is not it: rows
        // put unread first, so an old unread post would rank a busy course low.
        .sortedByDescending { cluster -> cluster.items.maxOfOrNull { it.mkdate } ?: 0L }
        .forEach { result += it }
    return result
}

/**
 * The reader-visible text of an HTML body for searching: tags become spaces,
 * the usual entities their characters, runs of whitespace one space.
 */
internal fun visibleText(html: String): String {
    if ('<' !in html && '&' !in html) return html
    val withoutTags = HTML_TAG.replace(html, " ")
    val decoded = HTML_ENTITY.replace(withoutTags) { match ->
        val name = match.groupValues[1]
        when {
            name.startsWith("#x", ignoreCase = true) -> name.drop(2).toIntOrNull(HEX)?.let(::codePointText)
            name.startsWith("#") -> name.drop(1).toIntOrNull()?.let(::codePointText)
            else -> NAMED_ENTITIES[name]
        } ?: match.value
    }
    return WHITESPACE.replace(decoded, " ").trim()
}

private fun codePointText(codePoint: Int): String? =
    if (Character.isValidCodePoint(codePoint)) String(Character.toChars(codePoint)) else null

// Linear: a tag also ends before the next `<`, so a never-closed `<<<<…` is not
// rescanned to the end from every `<`; an entity is at most 10 characters.
private val HTML_TAG = Regex("<[^<>]*>")
private val HTML_ENTITY = Regex("&(#[xX]?[0-9a-fA-F]{1,6}|[a-zA-Z]{2,8});")
private val WHITESPACE = Regex("\\s+")
private const val HEX = 16
private val NAMED_ENTITIES = mapOf(
    "amp" to "&",
    "lt" to "<",
    "gt" to ">",
    "quot" to "\"",
    "apos" to "'",
    "nbsp" to " ",
    "auml" to "ä",
    "ouml" to "ö",
    "uuml" to "ü",
    "Auml" to "Ä",
    "Ouml" to "Ö",
    "Uuml" to "Ü",
    "szlig" to "ß",
)
