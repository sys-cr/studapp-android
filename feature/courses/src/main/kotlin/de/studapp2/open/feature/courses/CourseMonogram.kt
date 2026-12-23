// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import java.text.Normalizer

/** Characters that split a title into words for the monogram, besides whitespace. */
private val MONOGRAM_SEPARATORS = setOf('\u2013', '\u2014')

/** Combining marks left over once a letter is decomposed. */
private val COMBINING_MARKS = Regex("\\p{Mn}+")

/**
 * One or two letters for the course avatar: the first letter of the title and
 * the first letter of its second word, upper case and without diacritics
 * ("Übung Analysis" → "UA"). A title without letters gets "?".
 */
internal fun courseMonogram(title: String): String {
    val words = title.splitWords().filter { it.isNotEmpty() }
    val first = words.firstOrNull()?.first() ?: return "?"
    val second = words.getOrNull(1)?.first()
    return listOfNotNull(first, second).joinToString("") { foldedUppercase(it) }
}

private fun foldedUppercase(char: Char): String =
    Normalizer.normalize(char.toString(), Normalizer.Form.NFD)
        .replace(COMBINING_MARKS, "")
        .uppercase()

/** Splits at whitespace and dashes; empty pieces stay in and are dropped by the caller. */
private fun String.splitWords(): List<String> {
    val parts = mutableListOf<String>()
    val current = StringBuilder()
    forEach { char ->
        if (char.isWhitespace() || char in MONOGRAM_SEPARATORS) {
            parts += current.toString()
            current.clear()
        } else {
            current.append(char)
        }
    }
    parts += current.toString()
    return parts
}
