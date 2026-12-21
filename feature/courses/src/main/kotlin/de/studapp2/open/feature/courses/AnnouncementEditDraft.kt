// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import de.studapp2.open.core.domain.Announcement

/**
 * What the composer starts with when it edits [Announcement].
 *
 * @property title Current title.
 * @property body Current body as plain text, see [editableAnnouncementBody].
 * @property losesFormatting True when saving would drop web formatting.
 * @property hasExpiry Whether the announcement has a visibility end.
 * @property expiresAtMillis Last visible day as UTC midnight, the way the date
 *   picker reports a day; null without an end.
 */
internal data class AnnouncementEditDraft(
    val title: String,
    val body: String,
    val losesFormatting: Boolean,
    val hasExpiry: Boolean,
    val expiresAtMillis: Long?,
)

/** Builds the composer's starting point for editing [announcement]. */
internal fun announcementEditDraft(announcement: Announcement): AnnouncementEditDraft {
    val body = editableAnnouncementBody(announcement.content)
    val lastDay = announcement.expire?.takeIf { it > 0 }?.let(::lastVisibleDayMillis)
    return AnnouncementEditDraft(
        title = announcement.title,
        body = body.text,
        losesFormatting = body.losesFormatting,
        hasExpiry = lastDay != null,
        expiresAtMillis = lastDay,
    )
}

/**
 * Stud.IP stores the end of an announcement as the midnight after its last
 * visible day, and moves any end it receives to the midnight after that day.
 * The day before the stored end is therefore the one the lecturer chose;
 * returned as UTC midnight like the picker's own value, so saving without
 * touching the date sends back the same day.
 */
internal fun lastVisibleDayMillis(expireEpochSeconds: Long): Long =
    Math.floorDiv(expireEpochSeconds - 1, SECONDS_PER_DAY) * SECONDS_PER_DAY * MILLIS_PER_SECOND

private const val SECONDS_PER_DAY = 86_400L
private const val MILLIS_PER_SECOND = 1_000L

/**
 * An announcement body prepared for the plain-text composer.
 *
 * @property text What the body field starts with.
 * @property losesFormatting True when the stored body carries formatting
 *   (bold, links, lists …) that plain text cannot keep, so saving would drop it.
 */
internal data class EditableAnnouncementBody(val text: String, val losesFormatting: Boolean)

/**
 * Turns a stored announcement body into the text the composer edits.
 *
 * The composer writes plain text, as creating does; Stud.IP keeps such a body
 * as it is and shows it with its line breaks. A body without Stud.IP's HTML
 * marker is therefore that same text and comes back unchanged – an edit
 * without changes must not alter it. A body with the marker came from the
 * web editor: its paragraphs and line breaks become newlines, list items
 * Stud.IP's `- ` list markup, tags are dropped and entities decoded.
 */
internal fun editableAnnouncementBody(stored: String): EditableAnnouncementBody {
    val marker = HTML_MARKER.find(stored) ?: return EditableAnnouncementBody(stored, losesFormatting = false)
    val html = stored.substring(marker.range.last + 1)
    return EditableAnnouncementBody(
        text = htmlToEditableText(html),
        losesFormatting = FORMATTING_TAG.containsMatchIn(html),
    )
}

private fun htmlToEditableText(html: String): String {
    val flowed = html
        .replace(INVISIBLE_BLOCK, "")
        .replace(COMMENT, "")
        // Source whitespace has no meaning in HTML; only tags break lines.
        .replace(WHITESPACE, " ")
        .replace(LINE_BREAK, "\n")
        .replace(LIST_ITEM, "\n- ")
        .replace(BLOCK_END, "\n\n")
        .replace(CELL_END, " ")
        .replace(TAG, "")
    val decoded = decodeEntities(flowed)
    return decoded.lines()
        .joinToString("\n") { it.trim() }
        .replace(BLANK_LINES, "\n\n")
        .trim()
}

private fun decodeEntities(text: String): String = ENTITY.replace(text) { match ->
    val name = match.groupValues[1]
    when {
        name.startsWith("#x", ignoreCase = true) -> name.drop(2).toIntOrNull(HEX)?.let(::codePoint)
        name.startsWith("#") -> name.drop(1).toIntOrNull()?.let(::codePoint)
        else -> NAMED_ENTITIES[name]
    } ?: match.value
}

private fun codePoint(value: Int): String? =
    if (Character.isValidCodePoint(value) && value != 0) String(Character.toChars(value)) else null

private const val HEX = 16

/** Stud.IP's `Markup::HTML_MARKER_REGEXP`. */
private val HTML_MARKER = Regex("^\\s*<!--\\s*HTML.*?-->", RegexOption.IGNORE_CASE)

// Linear in the body: a tag also ends before the next `<`, so a never-closed
// `<a<a<a…` is not rescanned to the end from every `<`, and an unclosed comment
// or script block runs to the end once (as in a browser) instead of failing there.
private val INVISIBLE_BLOCK = Regex(
    "<(script|style)\\b[^<>]*>.*?(</\\1\\s*>|$)",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
)
private val COMMENT = Regex("<!--.*?(-->|$)", RegexOption.DOT_MATCHES_ALL)
private val WHITESPACE = Regex("\\s+")
private val LINE_BREAK = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
private val LIST_ITEM = Regex("<li\\b[^<>]*>", RegexOption.IGNORE_CASE)
private val BLOCK_END = Regex(
    "</(p|div|h[1-6]|blockquote|pre|ul|ol|table|tr)\\s*>|<hr\\b[^<>]*>",
    RegexOption.IGNORE_CASE,
)
private val CELL_END = Regex("</t[dh]\\s*>", RegexOption.IGNORE_CASE)
private val TAG = Regex("<[^<>]*>")
private val BLANK_LINES = Regex("\n{3,}")
private val ENTITY = Regex("&(#[0-9]+|#[xX][0-9a-fA-F]+|[a-zA-Z]+);")

/** Tags whose effect a plain-text body cannot carry; paragraphs and breaks it can. */
private val FORMATTING_TAG = Regex(
    "<(b|strong|i|em|u|s|strike|del|a|ul|ol|li|table|img|h[1-6]|blockquote|pre|code|sup|sub|span|font)\\b",
    RegexOption.IGNORE_CASE,
)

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
    "euro" to "€",
    "ndash" to "–",
    "mdash" to "—",
    "hellip" to "…",
    "bdquo" to "„",
    "ldquo" to "“",
    "rdquo" to "”",
    "sbquo" to "‚",
    "lsquo" to "‘",
    "rsquo" to "’",
    "laquo" to "«",
    "raquo" to "»",
    "shy" to "",
)
