// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import kotlinx.serialization.Serializable

/**
 * The notice an operator configured for its instance (e.g. that the app is a
 * third-party application): the same text the web connect dialog shows. The
 * app displays it once after connecting and lets the person confirm it; a
 * changed [version] re-shows it. The text is the operator's own words and is
 * shown unchanged; only the device language picks between the variants.
 *
 * @property de German text.
 * @property en English text (the server falls it back to [de] when the
 *   operator left it empty).
 * @property version Marker that changes whenever the operator edits a text (a
 *   short hex prefix of a hash). The app stores it per site and re-shows the
 *   notice once it differs.
 */
@Serializable
data class OrganizationDisclaimer(
    val de: String,
    val en: String,
    val version: String,
) {
    /**
     * The text for the device language: a code beginning with `en`
     * (case-insensitive) gets the English variant, every other the German.
     */
    fun textForLanguage(languageCode: String): String =
        if (languageCode.lowercase().startsWith("en")) en else de
}

/**
 * A notice the app still has to show and have confirmed for a site.
 *
 * @property orgId Site the notice belongs to ([Organization.id]).
 * @property disclaimer The operator's own words in both languages. The screen
 *   picks the text, so it follows a language change while the notice is open.
 */
data class PendingDisclaimer(
    val orgId: String,
    val disclaimer: OrganizationDisclaimer,
) {
    /** The [OrganizationDisclaimer.version] to store once confirmed. */
    val version: String get() = disclaimer.version
}

/**
 * Decides whether the app must show an operator notice after connecting.
 *
 * Pure logic, so the rule is unit-tested without a store or UI: a site that
 * announces a disclaimer whose version is not the one already confirmed for
 * that site yields a [PendingDisclaimer]; anything else yields `null`.
 */
object DisclaimerGate {
    /**
     * The notice to show once, or `null` when there is nothing to show (no
     * disclaimer announced, or its version is already confirmed).
     *
     * @param organization the connected site's snapshot.
     * @param confirmedVersion the version the person last confirmed for this
     *   site, or `null` when they confirmed none.
     */
    fun pending(organization: Organization, confirmedVersion: String?): PendingDisclaimer? {
        val disclaimer = organization.disclaimer ?: return null
        if (disclaimer.version == confirmedVersion) return null
        return PendingDisclaimer(orgId = organization.id, disclaimer = disclaimer)
    }
}
