// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import kotlinx.serialization.Serializable

/**
 * Category of an [ExternalLink]. Drives the default label and Material symbol
 * when the org record does not provide its own.
 *
 * The wire value is camelCase (platform-identical to iOS). Unknown wire values
 * are dropped via [fromWire] rather than failing the decode – a future
 * server-side type must never crash an older client.
 */
enum class ExternalLinkType {
    /** Campus management system (enrolment, grades). */
    CampusManagement,

    /** Institution homepage. */
    Homepage,

    /** Canteen / dining information. */
    Mensa,

    /** University library. */
    Library,

    /** IT service desk. */
    ItHelp,

    /**
     * The institution's privacy policy (`privacy_policy_url` in app-connect).
     * Shown on the privacy screen, not in the link list; absent → no link.
     */
    PrivacyPolicy,

    /** Any other curated link. */
    Other,
    ;

    companion object {
        /** Maps a camelCase wire value onto a case, or `null` when unknown. */
        fun fromWire(raw: String): ExternalLinkType? = when (raw) {
            "campusManagement" -> CampusManagement
            "homepage" -> Homepage
            "mensa" -> Mensa
            "library" -> Library
            "itHelp" -> ItHelp
            "privacyPolicy" -> PrivacyPolicy
            "other" -> Other
            else -> null
        }
    }
}

/**
 * One typed, maintainer-curated external link on an [Organization].
 *
 * Rendered in the "Meine Hochschule" settings section and, optionally, as a
 * managed home widget. Opened through a Custom Tab. Validated to https +
 * org-domain allowlist by [ExternalLinkSanitizer] before it is ever opened.
 *
 * @property type Link category.
 * @property label Custom label, or null to use the type's default label.
 * @property url Target URL.
 * @property icon Custom Material symbol name, or null to use the type's default icon.
 */
@Serializable
data class ExternalLink(
    val type: ExternalLinkType,
    val label: String? = null,
    val url: String,
    val icon: String? = null,
)
