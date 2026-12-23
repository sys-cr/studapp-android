// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * Defense line against XSS in HTML bodies that Stud.IP delivers via the
 * JSON:API (typically from the WYSIWYG editor – filtered server-side, but
 * defense-in-depth is required before a web view shows them).
 *
 * A single linear pass reads the markup the way a browser tokenizer does and
 * writes every tag back out in one canonical form. Structural markup (p,
 * strong, a, ul, table, figure, img, …) survives; removed are
 *  - script / style / iframe / noscript / noembed / noframes including their
 *    content, and the tags object / embed / form / meta / link / base /
 *    applet / frame / frameset themselves,
 *  - `on*` event attributes,
 *  - attribute values that carry a `javascript:`, `vbscript:` or
 *    `data:text/html` URL once references, tabs and newlines are decoded the
 *    way a URL parser sees them (the value becomes `blocked:`),
 *  - comments, doctype and processing instructions, and a tag left open at
 *    the end.
 *
 * Canonical output: text never contains a raw `<`, attribute values are
 * always double-quoted with `"`, `<` and `>` escaped, so nothing downstream
 * reads a tag the sanitizer did not write, and [sanitize] is a fixpoint.
 * The web view that shows the result additionally has JavaScript and network
 * loads off and a `default-src 'none'` content security policy.
 *
 * Same rules as the iOS `HtmlBodySanitizer`.
 */
object HtmlBodySanitizer {
    /** Longest body [sanitize] looks at; the rest is cut off (256 KiB, as on iOS). */
    const val MAX_INPUT_LENGTH = 256 * 1_024

    /** [html] without scripts and dangerous attributes, in canonical form. */
    fun sanitize(html: String): String {
        // The pass is linear; the cap bounds memory and rendering work.
        val input = if (html.length > MAX_INPUT_LENGTH) html.substring(0, MAX_INPUT_LENGTH) else html
        val output = HtmlTokenRewriter(input).rewrite()
        // Escaping can make the output longer than the input. Cutting it
        // before a tag keeps it a fixpoint: a second call neither truncates
        // nor finds anything to change.
        if (output.length <= MAX_INPUT_LENGTH) return output
        val head = output.substring(0, MAX_INPUT_LENGTH)
        val lastTag = head.lastIndexOf('<')
        return if (lastTag >= 0) head.substring(0, lastTag) else head
    }
}
