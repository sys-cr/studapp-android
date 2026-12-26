// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.util

/** [html] without what a browser never shows: script and style blocks, and comments. */
fun withoutInvisibleHtml(html: String): String = html.replace(INVISIBLE_BLOCK, "").replace(COMMENT, "")

/** The characters behind the entities of [text]; an unknown one stays as written. */
fun decodeHtmlEntities(text: String): String = ENTITY.replace(text) { match ->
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

// Linear in the text: an unclosed comment or script block runs to the end once
// (as in a browser) instead of failing there, and a tag ends before the next `<`.
private val INVISIBLE_BLOCK = Regex(
    "<(script|style)\\b[^<>]*>.*?(</\\1\\s*>|$)",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
)
private val COMMENT = Regex("<!--.*?(-->|$)", RegexOption.DOT_MATCHES_ALL)
private val ENTITY = Regex("&(#[0-9]+|#[xX][0-9a-fA-F]+|[a-zA-Z]+);")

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
