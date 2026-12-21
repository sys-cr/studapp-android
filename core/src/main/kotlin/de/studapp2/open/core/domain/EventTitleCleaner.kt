// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * Strips the internal Stud.IP course code from a composed title at the display
 * layer. Stud.IP composes event / schedule / root-folder titles as
 * `"<Type>: <Course-Code> <Display-Name>"` or `"<Course-Code> <Display-Name>"`
 * (e.g. `"Vorlesung: TISS26.413 Logik – Vertiefung"`). The code (`TISS26.413`)
 * is irrelevant to students and only eats scarce UI space, so we drop it for
 * display while leaving the raw domain title untouched (for search). Mirrors the
 * iOS EventTitleCleaner exactly (same regex).
 */
object EventTitleCleaner {
    // ^(.*?:\s+)?  optional type prefix ("Vorlesung: ")
    // ([A-Z][A-Z0-9]*\.[A-Z0-9]+(?:\.[A-Z0-9]+)*)  the course code
    // \s+(.+)$     separator + the rest (the human name)
    private val pattern =
        Regex("""^(.*?:\s+)?([A-Z][A-Z0-9]*\.[A-Z0-9]+(?:\.[A-Z0-9]+)*)\s+(.+)$""")

    /** Returns [raw] without the course-code token, or [raw] unchanged if none. */
    fun clean(raw: String): String {
        val match = pattern.matchEntire(raw.trim()) ?: return raw
        val prefix = match.groupValues[1]
        val rest = match.groupValues[3]
        return prefix + rest
    }

    /**
     * The internal Stud.IP course-code token in [raw] (e.g. "TISS26.413"), or null
     * if the title carries none. Used by exports that surface the code as its own
     * column/field instead of embedding it in the title.
     */
    fun courseCode(raw: String): String? {
        val groups = pattern.matchEntire(raw.trim())?.groupValues ?: return null
        return groups[2].takeIf { it.isNotBlank() }
    }
}
