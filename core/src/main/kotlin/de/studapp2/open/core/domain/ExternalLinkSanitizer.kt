// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import java.net.URI

/**
 * Edge validation for maintainer-curated external URLs (campus links + mensa).
 *
 * Although org records are maintainer-curated, they come from a remote
 * source – every URL crosses a trust boundary and is validated before it is
 * opened:
 *
 *  - https-only (no http, no custom schemes).
 *  - No embedded credentials (`user:pass@host`).
 *  - Org-domain allowlist: campus links must share the institution's
 *    registrable domain (eTLD+1). The mensa `link` fallback uses only the
 *    looser [isSafe] check, since a Studierendenwerk page legitimately lives
 *    on a foreign domain.
 *
 * Pure, stateless. Platform-identical logic to the iOS `ExternalLinkSanitizer`.
 */
object ExternalLinkSanitizer {

    /** Parsed host of a URL string, or `null` if unparseable/blank. */
    fun hostOf(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return runCatching { URI(url).host }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    /**
     * Transport-level safety, independent of any institution: https + no
     * embedded credentials. Used for the mensa `link` fallback whose target is
     * a maintainer-curated, org-bound Studierendenwerk page on a foreign domain.
     */
    fun isSafe(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (uri.scheme?.lowercase() != "https") return false
        if (uri.userInfo != null) return false
        return !uri.host.isNullOrBlank()
    }

    /**
     * Whether [url] may be opened for an institution rooted at [orgHost]:
     * [isSafe] and on the same registrable domain as [orgHost].
     */
    fun isAllowed(url: String, orgHost: String): Boolean {
        if (!isSafe(url)) return false
        val host = hostOf(url)?.lowercase() ?: return false
        val orgDomain = registrableDomain(orgHost.lowercase())
        if (orgDomain.isEmpty()) return false
        return registrableDomain(host) == orgDomain
    }

    /**
     * Filters the org record's links: drops any whose URL fails validation
     * against [orgHost]. Suppresses the `mensa` type when [suppressMensa] is
     * set (a structured [MensaProvider] takes precedence).
     */
    /**
     * The sanitized links split for the settings: the list for "Meine
     * Hochschule" without the privacy policy, which has its own place on the
     * privacy screen, and that policy's address – `null` when the institution
     * provides none, so the link stays hidden.
     */
    fun institutionLinks(links: List<ExternalLink>, orgHost: String, suppressMensa: Boolean): InstitutionLinks {
        val allowed = allowedLinks(links, orgHost, suppressMensa)
        return InstitutionLinks(
            listed = allowed.filterNot { it.type == ExternalLinkType.PrivacyPolicy },
            privacyPolicyUrl = allowed.firstOrNull { it.type == ExternalLinkType.PrivacyPolicy }?.url,
        )
    }

    fun allowedLinks(
        links: List<ExternalLink>,
        orgHost: String,
        suppressMensa: Boolean,
    ): List<ExternalLink> = links.filter { link ->
        if (suppressMensa && link.type == ExternalLinkType.Mensa) return@filter false
        isAllowed(link.url, orgHost)
    }

    /**
     * Heuristic registrable domain (eTLD+1): the last two labels of the host.
     * Covers the German academic hosts in scope (`*.de`, `*.uni-x.de`); misses
     * multi-label public suffixes (`co.uk`), which then only match themselves.
     */
    fun registrableDomain(host: String): String {
        val labels = host.split(".").filter { it.isNotEmpty() }
        if (labels.size < 2) return host
        return labels.takeLast(2).joinToString(".")
    }
}

/** Result of [ExternalLinkSanitizer.institutionLinks]. */
data class InstitutionLinks(val listed: List<ExternalLink>, val privacyPolicyUrl: String?)
