// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

import de.studapp2.open.core.domain.ExternalLinkSanitizer
import de.studapp2.open.core.domain.HtmlBodySanitizer

/**
 * The HTML of a `text` block, ready for the web view.
 *
 * Authors lay out Courseware text with tables, figures and pictures next to
 * text, so pictures stay where they are in the markup. The web view only
 * allows `data:` images; an internal picture therefore keeps its tag with
 * `src` set to a placeholder (`studapp-file:<id>`), which the app replaces
 * with the picture's data once it has loaded it natively.
 *
 * - The input is cut to [MAX_HTML_LENGTH] characters **before** anything
 *   parses it; [Rich.truncated] then asks for the hint and the web jump.
 * - It is sanitized ([HtmlBodySanitizer]) first; the rewriter works on the
 *   canonical output, where the first `>` after a `<` ends the tag.
 * - An image counts as internal only when [CoursewareFileLinks.sendfile]
 *   recognises it (relative to the instance or on its host, `sendfile.php`,
 *   one `file_id` of 32 hex digits); it is then loaded through the file
 *   route. Every other image is external: its tag becomes a link the person
 *   may open, so it is never loaded.
 * - An `alt` that merely repeats the address is no description: an internal
 *   picture then carries its file name as `alt` (or none), an external one
 *   its host.
 * - A link to a file of the instance ([CoursewareFileLinks.link]) points to
 *   `studapp-file-open:<id>[?type=<MIME type>]` instead, so the app opens
 *   the file itself, and starts with a decorative icon whose `src` is
 *   `studapp-file-icon:<MIME type>` (empty when the file name gives none);
 *   the app replaces it with the icon's data.
 *
 * Same rules as the iOS `CoursewareRichText`.
 */
object CoursewareText {
    /** Longest HTML a text block may have before it is cut (256 KiB, as on iOS). */
    const val MAX_HTML_LENGTH = HtmlBodySanitizer.MAX_INPUT_LENGTH

    /** Scheme of the placeholder `src` an internal picture carries until it has loaded. */
    const val PLACEHOLDER_SCHEME = "studapp-file"

    /** Class of the link written in place of an external picture. */
    const val EXTERNAL_IMAGE_CLASS = "studapp-external-image"

    /** Scheme of a link to a file of the instance, which the app opens itself. */
    const val FILE_LINK_SCHEME = "studapp-file-open"

    /** Class of a link to a file of the instance. */
    const val FILE_LINK_CLASS = "studapp-file-link"

    /** Scheme of the placeholder `src` of a file link's icon; the MIME type follows. */
    const val FILE_ICON_SCHEME = "studapp-file-icon"

    /** Class of a file link's icon. */
    const val FILE_ICON_CLASS = "studapp-file-icon"

    /** What a [FILE_LINK_SCHEME] address names: the file and the MIME type its name stands for. */
    data class FileLinkTarget(val fileId: String, val mimeType: String?)

    /** The target of a [FILE_LINK_SCHEME] address (`studapp-file-open:<id>[?type=<MIME type>]`), else null. */
    fun fileLinkTarget(address: String): FileLinkTarget? {
        if (!address.startsWith("$FILE_LINK_SCHEME:")) return null
        val rest = address.removePrefix("$FILE_LINK_SCHEME:")
        val fileId = rest.substringBefore('?').takeIf(CoursewareIds::isFileId) ?: return null
        val mimeType = rest.substringAfter("?type=", missingDelimiterValue = "").takeIf { it.isNotEmpty() }
        return FileLinkTarget(fileId, mimeType)
    }

    /** An internal picture of a text block. */
    data class Image(val fileId: String, val alt: String?, val fileName: String?) {
        /** The `src` attribute the picture carries in [Rich.html]. */
        val placeholderSource: String get() = "$PLACEHOLDER_SCHEME:$fileId"
    }

    /** Sanitized HTML with its internal pictures (each file once), and whether it had to be cut. */
    data class Rich(val html: String, val images: List<Image>, val truncated: Boolean) {
        /** Whether the HTML shows anything besides whitespace. */
        val hasVisibleContent: Boolean
            get() = "<img" in html || "<table" in html || "<hr" in html || html.replace(VISIBLE_TEXT, "").isNotEmpty()
    }

    private val CANONICAL_ATTRIBUTE = Regex("""\s([A-Za-z_][A-Za-z0-9_:.-]*)="([^"]*)"""")

    // A tag also ends before the next `<`, so a stray `<` is not rescanned to the end.
    private val VISIBLE_TEXT = Regex("<[^<>]*>|&nbsp;|&#160;|\\s")

    /**
     * Rewrites [html]; [instanceHosts] are the host names of the instance
     * (lower case), against which internal images are recognised.
     */
    fun parse(html: String, instanceHosts: Set<String>): Rich {
        val truncated = html.length > MAX_HTML_LENGTH
        val sanitized = HtmlBodySanitizer.sanitize(if (truncated) html.substring(0, MAX_HTML_LENGTH) else html)
        val images = LinkedHashMap<String, Image>()
        val output = StringBuilder(sanitized.length)
        var cursor = 0
        var open = sanitized.indexOf('<')
        // Canonical output never leaves a tag open; a stray one is dropped.
        var close = if (open < 0) -1 else sanitized.indexOf('>', open)
        while (close >= 0) {
            output.append(sanitized, cursor, open)
            val tag = sanitized.substring(open, close + 1)
            output.append(
                when {
                    isImage(tag) -> image(tag, instanceHosts, images)
                    isLink(tag) -> link(tag, instanceHosts)
                    else -> tag
                },
            )
            cursor = close + 1
            open = sanitized.indexOf('<', cursor)
            close = if (open < 0) -1 else sanitized.indexOf('>', open)
        }
        output.append(sanitized, cursor, if (open < 0) sanitized.length else open)
        return Rich(output.toString(), images.values.toList(), truncated)
    }

    private fun isImage(tag: String): Boolean {
        if (!tag.regionMatches(1, "img", 0, 3, ignoreCase = true)) return false
        val next = tag.getOrNull(4)
        return next == null || next == ' ' || next == '>' || next == '/'
    }

    private fun isLink(tag: String): Boolean = tag.regionMatches(1, "a ", 0, 2, ignoreCase = true)

    /**
     * The opening `<a>` of a link to a file of the instance, pointing to the
     * app and followed by the file's icon; every other tag unchanged.
     */
    private fun link(tag: String, instanceHosts: Set<String>): String {
        val href = attributes(tag)["href"] ?: return tag
        val file = CoursewareFileLinks.link(href, instanceHosts) ?: return tag
        // The MIME types of the table are plain `type/subtype` values; nothing in them needs escaping.
        val mimeType = CoursewareFileLinks.mimeTypeOf(file.fileName).orEmpty()
        val type = if (mimeType.isEmpty()) "" else "?type=$mimeType"
        return "<a class=\"$FILE_LINK_CLASS\" href=\"$FILE_LINK_SCHEME:${file.fileId}$type\">" +
            "<img class=\"$FILE_ICON_CLASS\" src=\"$FILE_ICON_SCHEME:$mimeType\" alt=\"\" aria-hidden=\"true\">"
    }

    /** The rewritten tag of one `<img>`; collects internal pictures into [images]. */
    private fun image(tag: String, instanceHosts: Set<String>, images: MutableMap<String, Image>): String {
        val values = attributes(tag)
        val src = values["src"]?.trim()?.takeIf { it.isNotEmpty() } ?: return ""
        val alt = CoursewareFileLinks.caption(values["alt"], src)
        val internal = internalFile(src, instanceHosts)
        if (internal != null) {
            val image = images.getOrPut(internal.first) { Image(internal.first, alt, internal.second) }
            val placed = replaceAttribute(tag, "src", image.placeholderSource)
            // An address as alt would show while the picture loads or when it cannot.
            val repeatsAddress = alt == null && values["alt"]?.isNotBlank() == true
            return if (repeatsAddress) replaceAttribute(placed, "alt", image.fileName.orEmpty()) else placed
        }
        val safe = ExternalLinkSanitizer.isSafe(src)
        val label = escape(alt ?: ExternalLinkSanitizer.hostOf(src).takeIf { safe }.orEmpty())
        return if (safe) {
            "<a class=\"$EXTERNAL_IMAGE_CLASS\" href=\"${escape(src)}\">$label</a>"
        } else {
            "<span class=\"$EXTERNAL_IMAGE_CLASS\">$label</span>"
        }
    }

    /** Attribute values of a canonical tag, references resolved; the first occurrence counts. */
    internal fun attributes(tag: String): Map<String, String> = CANONICAL_ATTRIBUTE.findAll(tag)
        .map { it.groupValues[1].lowercase() to decodeEntities(it.groupValues[2]) }
        .toList()
        .reversed()
        .toMap()

    /** [tag] with the value of attribute [name] set to [value]; unchanged without the attribute. */
    private fun replaceAttribute(tag: String, name: String, value: String): String {
        val opening = " $name=\""
        val start = tag.indexOf(opening, ignoreCase = true)
        if (start < 0) return tag
        val valueStart = start + opening.length
        val end = tag.indexOf('"', valueStart)
        if (end < 0) return tag
        return tag.substring(0, valueStart) + escape(value) + tag.substring(end)
    }

    internal fun escape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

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
