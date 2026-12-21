// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

/**
 * Splits the HTML of a `text` block at its images, so the app can show the
 * text with its own renderer (which drops images) and the pictures natively
 * in between.
 *
 * - The input is cut to [MAX_HTML_LENGTH] characters **before** anything
 *   parses it; [Split.truncated] then asks for the hint and the web jump.
 * - A layout table ([CoursewareLayoutTables]) is unwrapped first: its cells
 *   stand one below the other, so its pictures split the text where their
 *   cells were.
 * - An image on the top level of the text splits it there. Images inside a
 *   data table or a list cannot be placed in between; they follow after the
 *   block.
 * - An image counts as internal only when [CoursewareFileLinks.sendfile]
 *   recognises it (relative to the instance or on its host, `sendfile.php`,
 *   one `file_id` of 32 hex digits); it is then loaded through the file
 *   route. Every other image is external and never loaded.
 * - An `alt` that merely repeats the address is dropped, so it never shows
 *   as the picture's description.
 * - Comments, `script` and `style` content are skipped, so an image tag
 *   written there neither splits the text nor becomes an image.
 *
 * The text segments stay HTML: sanitising them is the renderer's job.
 */
object CoursewareText {
    /** Longest HTML a text block may have before it is cut (256 KiB, as on iOS). */
    const val MAX_HTML_LENGTH = 256 * 1_024

    /** One piece of a text block. */
    sealed interface Segment {
        /** HTML between two images. */
        data class Html(val html: String) : Segment

        /** An image of the instance, loaded through the file route. */
        data class InternalImage(val fileId: String, val alt: String?, val fileName: String?) : Segment

        /** An image elsewhere; offered as a link only. */
        data class ExternalImage(val url: String, val alt: String?) : Segment
    }

    /** The pieces of a text block, and whether its HTML had to be cut. */
    data class Split(val segments: List<Segment>, val truncated: Boolean)

    // Linear in the input: a tag also ends before the next `<`, so a
    // never-closed `<a<a<a…` is not rescanned to the end from every `<`, and an
    // unclosed comment or script runs to the end once instead of failing there.
    internal val SKIPPED = Regex(
        "<!--.*?(-->|$)|<(script|style)\\b[^<>]*>.*?(</\\2\\s*>|$)",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    internal val TAG = Regex("<\\s*(/?)\\s*([A-Za-z][A-Za-z0-9]*)([^<>]*)>")
    private val ATTRIBUTE = Regex(
        """(?:^|\s)(src|alt)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'>]+))""",
        RegexOption.IGNORE_CASE,
    )
    private val NESTING = setOf("table", "ul", "ol")
    private val VISIBLE_TEXT = Regex("<[^<>]*>|&nbsp;|&#160;|\\s")

    /**
     * Splits [html]; [instanceHosts] are the host names of the instance
     * (lower case), against which internal images are recognised.
     */
    fun split(html: String, instanceHosts: Set<String>): Split {
        val truncated = html.length > MAX_HTML_LENGTH
        val input = CoursewareLayoutTables.unwrap(if (truncated) html.substring(0, MAX_HTML_LENGTH) else html)
        val walk = Walk(input, SkippedRanges(input))
        TAG.findAll(input).filterNot(walk.skipped::contains).forEach { tag ->
            val closing = tag.groupValues[1].isNotEmpty()
            val name = tag.groupValues[2].lowercase()
            if (name in NESTING) {
                walk.depth = (if (closing) walk.depth - 1 else walk.depth + 1).coerceAtLeast(0)
            } else if (name == "img" && !closing) {
                image(tag.groupValues[3], instanceHosts)?.let { walk.image(it, tag.range) }
            }
        }
        return Split(walk.finish(), truncated)
    }

    /** State of one pass over a text block. */
    private class Walk(private val input: String, val skipped: SkippedRanges) {
        var depth = 0
        private var cursor = 0
        private val segments = ArrayList<Segment>()
        private val trailing = ArrayList<Segment>()

        fun image(image: Segment, range: IntRange) {
            if (depth > 0) {
                trailing += image
            } else {
                addHtml(segments, input.substring(cursor, range.first))
                segments += image
                cursor = range.last + 1
            }
        }

        fun finish(): List<Segment> {
            addHtml(segments, input.substring(cursor))
            return segments + trailing
        }
    }

    /**
     * The comments, `script` and `style` content of [input]. Tags must be
     * asked in text order, so one pass over the ranges suffices.
     */
    internal class SkippedRanges(input: String) {
        private val ranges = SKIPPED.findAll(input).map { it.range }.toList()
        private var next = 0

        fun contains(tag: MatchResult): Boolean {
            while (next < ranges.size && ranges[next].last < tag.range.first) next++
            return next < ranges.size && tag.range.first in ranges[next]
        }
    }

    private fun addHtml(into: MutableList<Segment>, html: String) {
        if (html.replace(VISIBLE_TEXT, "").isNotEmpty()) into += Segment.Html(html)
    }

    /** The image an `<img>` tag's [attributes] describe, or null without a usable `src`. */
    internal fun image(attributes: String, instanceHosts: Set<String>): Segment? {
        val values = ATTRIBUTE.findAll(attributes).associate { match ->
            val raw = match.groupValues.drop(2).firstOrNull { it.isNotEmpty() }.orEmpty()
            match.groupValues[1].lowercase() to decodeEntities(raw)
        }
        val src = values["src"]?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        // An alt that only repeats the address is no description.
        val alt = CoursewareFileLinks.caption(values["alt"], src)
        val internal = internalFile(src, instanceHosts)
        return if (internal != null) {
            Segment.InternalImage(internal.first, alt, internal.second)
        } else {
            Segment.ExternalImage(src, alt)
        }
    }

    /**
     * The file id and name of an instance image ([CoursewareFileLinks.sendfile]):
     * relative to the instance (with or without a leading slash) or on one of
     * [instanceHosts], last path segment `sendfile.php`, exactly one `file_id`
     * of 32 hex digits. Null for everything else.
     */
    fun internalFile(src: String, instanceHosts: Set<String>): Pair<String, String?>? =
        CoursewareFileLinks.sendfile(src, instanceHosts)?.let { it.fileId to it.fileName }

    /** Resolves the character references attribute values carry (`&amp;`, `&#38;`, `&#x26;` …). */
    internal fun decodeEntities(value: String): String = ENTITY.replace(value) { match ->
        val body = match.groupValues[1]
        when {
            body.startsWith("#x", ignoreCase = true) -> body.drop(2).toIntOrNull(HEX)?.let(::codePoint)
            body.startsWith("#") -> body.drop(1).toIntOrNull()?.let(::codePoint)
            else -> NAMED[body.lowercase()]
        } ?: match.value
    }

    private fun codePoint(value: Int): String? =
        value.takeIf { Character.isValidCodePoint(it) && it != 0 }?.let { String(Character.toChars(it)) }

    private val ENTITY = Regex("&(#[0-9]{1,7}|#[xX][0-9A-Fa-f]{1,6}|[A-Za-z]{2,6});")
    private const val HEX = 16
    private val NAMED = mapOf("amp" to "&", "quot" to "\"", "apos" to "'", "lt" to "<", "gt" to ">", "nbsp" to " ")
}
