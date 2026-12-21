// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * The body of an announcement or a message as Stud.IP stores it. Stud.IP
 * treats a body as HTML only when it starts with its HTML marker
 * (`<!--HTML-->`, Markup::isHtml); everything else is plain text whose line
 * breaks matter. Bodies written in this app carry no marker.
 */
object StudIpBody {
    private val HTML_MARKER = Regex("""^\s*<!--\s*HTML.*?-->""", RegexOption.IGNORE_CASE)

    /** Whether Stud.IP would render [raw] as HTML. */
    fun isHtml(raw: String): Boolean = HTML_MARKER.containsMatchIn(raw)

    /** [raw] as HTML: unchanged when marked, otherwise escaped with its line breaks kept. */
    fun toHtml(raw: String): String {
        if (isHtml(raw)) return raw
        return raw.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\r\n", "\n")
            .replace("\n", "<br>")
    }
}
