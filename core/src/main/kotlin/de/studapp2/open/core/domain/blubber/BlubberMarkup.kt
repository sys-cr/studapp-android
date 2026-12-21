// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.blubber

/**
 * Server HTML to the body the app stores for a channel or a message.
 *
 * Stud.IP renders chat text into a `formatted-content` container. The app
 * keeps the unwrapped remainder and renders it through the allow-list rich
 * text component – never through a WebView, and never re-parsed while
 * scrolling.
 */
object BlubberMarkup {
    /** Unwraps the container; returns null for an empty body. */
    fun body(contentHtml: String?): String? {
        val unwrapped = unwrap(contentHtml ?: return null).trim()
        return unwrapped.ifEmpty { null }
    }

    /**
     * Plain text of a body: tags dropped, block ends turned into spaces, the
     * five predefined entities decoded, runs of whitespace collapsed. Used for
     * list previews, screen readers and the outbox duplicate check.
     */
    fun plainText(html: String): String = html
        .replace(BLOCK_END, " ")
        .replace(TAG, "")
        .let(::decodeEntities)
        .replace(WHITESPACE, " ")
        .trim()

    private fun unwrap(html: String): String = CONTAINER.matchEntire(html.trim())?.groupValues?.get(1) ?: html

    private fun decodeEntities(text: String): String = text
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&amp;", "&")

    private val CONTAINER =
        Regex("""<div class="formatted-content[^"]*">([\s\S]*)</div>""", RegexOption.IGNORE_CASE)
    private val BLOCK_END = Regex("""</(p|div|li|ul|ol|blockquote|pre|h[1-6])>|<br\s*/?>""", RegexOption.IGNORE_CASE)

    // A tag ends at the next `<` too: with `[^>]*` every `<` of a never-closed
    // `<<<<…` rescanned the rest of the body, quadratic in the input length.
    private val TAG = Regex("<[^<>]*>")
    private val WHITESPACE = Regex("\\s+")
}
