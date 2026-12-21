// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * Validates the maintainer-curated institution support address.
 *
 * The address is remote input: it arrives with the organization record, so it is
 * untrusted at the edge. It ends up inside a `mailto:` URI, where a control
 * character or an embedded `?`/`&` would let the record inject extra header
 * fields (a second recipient, a `bcc`, a prepared body) into the mail app.
 * Anything not matching a plain `local@domain.tld` address is therefore
 * dropped whole rather than escaped – an institution with an unusable address
 * simply shows no support row.
 */
object SupportEmailSanitizer {

    private const val MAX_LENGTH = 254

    /** Whitespace and the URI-structural characters that would break out of
     *  the `mailto:` path into its query. */
    private val DISALLOWED = "?&#/\\<>,;:\"'()[]{}%".toSet()

    /**
     * Returns the trimmed address, or `null` if it is absent or not a plain
     * `local@domain.tld` address.
     */
    fun sanitized(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.length > MAX_LENGTH) return null
        if (trimmed.any { it.isWhitespace() || it.isISOControl() || it in DISALLOWED }) return null

        val parts = trimmed.split("@")
        if (parts.size != 2 || parts[0].isEmpty() || !isValidDomain(parts[1])) return null
        return trimmed
    }

    /**
     * The domain needs at least one dot with non-empty labels on both sides,
     * so a bare host ("localhost") or a trailing dot cannot pass.
     */
    private fun isValidDomain(domain: String): Boolean {
        val labels = domain.split(".")
        return labels.size >= 2 && labels.none { it.isEmpty() } && labels.last().length >= 2
    }
}
