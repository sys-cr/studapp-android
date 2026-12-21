// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.forum

import de.studapp2.open.core.domain.blubber.BlubberMarkup

/** A stretch of a posting: a quotation or the author's own text. */
data class ForumBodyPart(val html: String, val isQuote: Boolean)

/**
 * Forum HTML in both directions: the server's rendering to what the app stores
 * and shows, and typed text to the HTML a new posting is sent as.
 *
 * Everything the person typed or quotes is escaped first, so it can never turn
 * into markup.
 */
object ForumMarkup {
    /** The body without its `formatted-content` container; empty when there is none. */
    fun body(contentHtml: String?): String = BlubberMarkup.body(contentHtml).orEmpty()

    /** Plain text of a body, for quotes, screen readers and the duplicate check. */
    fun plainText(html: String): String {
        // Numeric entities become characters before the tags go, escaped again
        // where they stand for markup, so each entity is decoded exactly once.
        val characters = NUMERIC_ENTITY.replace(html) { match -> decodeEntity(match)?.let(::escape) ?: match.value }
        return BlubberMarkup.plainText(characters.replace(NBSP_ENTITY, " ").replace('\u00A0', ' '))
    }

    /**
     * Splits [html] into quotations and the text around them, in order. A
     * quotation inside another one stays part of the outer one, and an
     * unclosed one runs to the end.
     */
    fun parts(html: String): List<ForumBodyPart> {
        val parts = mutableListOf<ForumBodyPart>()
        var depth = 0
        var start = 0
        fun cut(end: Int, isQuote: Boolean) {
            val piece = html.substring(start, end).trim()
            if (plainText(piece).isNotEmpty()) parts += ForumBodyPart(piece, isQuote)
        }
        QUOTE_TAG.findAll(html).forEach { tag ->
            val closes = tag.value.startsWith("</")
            if (!closes) {
                if (depth == 0) {
                    cut(tag.range.first, isQuote = false)
                    start = tag.range.last + 1
                }
                depth++
            } else if (depth > 0) {
                depth--
                if (depth == 0) {
                    cut(tag.range.first, isQuote = true)
                    start = tag.range.last + 1
                }
            }
        }
        cut(html.length, isQuote = depth > 0)
        return parts
    }

    /**
     * What a posting says itself, without the quotations in it, so quoting an
     * answer does not repeat what it answered. A posting that is nothing but a
     * quotation yields its whole text.
     */
    fun ownText(html: String): String = parts(html).filterNot { it.isQuote }
        .joinToString(" ") { plainText(it.html) }
        .ifEmpty { plainText(html) }

    /**
     * Whether two bodies say the same, by letters and digits alone. The server
     * turns links, smileys and typography into markup, so punctuation and
     * spacing may come back changed.
     */
    fun saysTheSame(html: String, otherHtml: String): Boolean = comparable(html) == comparable(otherHtml)

    private fun comparable(html: String): String {
        val text = plainText(html)
        return text.filter { it.isLetterOrDigit() }.ifEmpty { text }
    }

    /**
     * The HTML of a reply: the quotation, if any, followed by the typed [text].
     * Empty when nothing was typed – a quotation alone is no reply.
     */
    fun reply(text: String, quote: ForumQuote?): String {
        val typed = paragraphs(text)
        if (typed.isEmpty()) return ""
        return quote?.let { quoteHtml(it) }.orEmpty() + typed
    }

    private fun quoteHtml(quote: ForumQuote): String {
        val body = escape(quote.plainText.trim()).replace("\n", "<br>")
        return "<blockquote><p><strong>${escape(quote.author)}:</strong></p><p>$body</p></blockquote>"
    }

    /** Escaped text; a blank line starts a paragraph, a single one a new line. */
    private fun paragraphs(text: String): String = text.replace("\r\n", "\n").trim()
        .split(PARAGRAPH_BREAK)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString("") { "<p>${escape(it).replace("\n", "<br>")}</p>" }

    private fun escape(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    private fun decodeEntity(match: MatchResult): String? {
        val digits = match.groupValues[1]
        val code = if (digits.startsWith("x", ignoreCase = true)) {
            digits.drop(1).toIntOrNull(HEX)
        } else {
            digits.toIntOrNull()
        }
        return code?.takeIf { Character.isValidCodePoint(it) && !Character.isISOControl(it) }
            ?.let { String(Character.toChars(it)) }
    }

    private const val HEX = 16
    private const val NBSP_ENTITY = "&nbsp;"
    private val NUMERIC_ENTITY = Regex("&#(x[0-9a-fA-F]{1,6}|[0-9]{1,7});")
    private val QUOTE_TAG = Regex("</?blockquote\\b[^<>]*>", RegexOption.IGNORE_CASE)
    private val PARAGRAPH_BREAK = Regex("\n[ \t]*\n")
}

/**
 * The posting a reply quotes.
 *
 * @property author The name shown to everyone who reads the reply; for an
 *   anonymous posting the word for "anonymous", never a name.
 */
data class ForumQuote(val postingId: String, val author: String, val plainText: String)
