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

    /**
     * Filters the org record's links: drops any whose URL fails validation
     * against [orgHost]. Suppresses the `mensa` type when [suppressMensa] is
     * set (a structured [MensaProvider] takes precedence).
     */
    fun allowedLinks(
        links: List<ExternalLink>,
        orgHost: String,
        suppressMensa: Boolean,
    ): List<ExternalLink> = links.filter { link ->
        if (suppressMensa && link.type == ExternalLinkType.Mensa) return@filter false
        isAllowed(link.url, orgHost)
    }

    /**
     * Second-level labels that country registries hand out as public suffixes:
     * `ac.at`, `co.uk`, `edu.au`, `gv.at`. Under a two-letter country TLD such
     * a label is part of the suffix, not the owner. Same list as on iOS.
     */
    private val PUBLIC_SECOND_LEVEL_LABELS = setOf(
        "ac", "co", "com", "edu", "gov", "govt", "gv", "mil", "net", "or", "org", "sch", "ltd", "plc", "nhs",
    )

    /**
     * Registrable domain (eTLD+1) of [host], without bundling the Public
     * Suffix List: the last two labels (`uni-x.de`), or the last three where
     * the second one is a public second level under a country TLD
     * (`tuwien.ac.at`). Treating a label as a suffix only narrows what counts
     * as the same institution.
     *
     * A host with too few labels for that and any IP literal return unchanged,
     * so they only match themselves. Same rule as iOS.
     */
    fun registrableDomain(host: String): String {
        val trimmed = host.removeSuffix(".")
        if (isIpLiteral(trimmed)) return trimmed
        val labels = trimmed.split(".")
        val underPublicSecondLevel = labels.size >= 2 &&
            labels.last().length == 2 &&
            labels[labels.size - 2] in PUBLIC_SECOND_LEVEL_LABELS
        val suffixLength = if (underPublicSecondLevel) 2 else 1
        if (labels.size <= suffixLength) return trimmed
        return labels.takeLast(suffixLength + 1).joinToString(".")
    }

    /** True for dotted-decimal IPv4 and for IPv6 (which always has `:`). */
    private fun isIpLiteral(host: String): Boolean = ':' in host || IPV4.matches(host)

    private val IPV4 = Regex("[0-9]+(\\.[0-9]+){3}")
}

/** Result of [ExternalLinkSanitizer.institutionLinks]. */
data class InstitutionLinks(val listed: List<ExternalLink>, val privacyPolicyUrl: String?)
