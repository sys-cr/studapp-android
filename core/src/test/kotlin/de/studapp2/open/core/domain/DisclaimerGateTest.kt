// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/**
 * The operator-notice gate shows a notice exactly when the site announces one
 * whose version is not the one already confirmed for that site. The
 * notice carries both languages; the one shown follows the device language.
 */
class DisclaimerGateTest {

    @Test
    fun `no disclaimer announced shows nothing`() {
        val org = organization(disclaimer = null)
        assertNull(DisclaimerGate.pending(org, confirmedVersion = null))
        assertNull(DisclaimerGate.pending(org, confirmedVersion = "abc"))
    }

    @Test
    fun `an unconfirmed version shows the notice`() {
        val org = organization(disclaimer = disclaimer(version = "a1b2c3"))
        val pending = DisclaimerGate.pending(org, confirmedVersion = null)
        assertEquals("studip.example.org", pending?.orgId)
        assertEquals("a1b2c3", pending?.version)
        assertEquals("Deutscher Hinweis", pending?.disclaimer?.textForLanguage("de"))
    }

    @Test
    fun `the same confirmed version shows nothing`() {
        val org = organization(disclaimer = disclaimer(version = "a1b2c3"))
        assertNull(DisclaimerGate.pending(org, confirmedVersion = "a1b2c3"))
    }

    @Test
    fun `a changed version shows the notice again`() {
        val org = organization(disclaimer = disclaimer(version = "new999"))
        val pending = DisclaimerGate.pending(org, confirmedVersion = "old111")
        assertEquals("new999", pending?.version)
    }

    @Test
    fun `the device language picks the variant`() {
        val org = organization(disclaimer = disclaimer(version = "v1"))
        assertEquals("English notice", textFor(org, "en"))
        assertEquals("English notice", textFor(org, "en-US"))
        assertEquals("Deutscher Hinweis", textFor(org, "de"))
        // Anything that is not English gets German.
        assertEquals("Deutscher Hinweis", textFor(org, "fr"))
    }

    private fun textFor(org: Organization, language: String) =
        DisclaimerGate.pending(org, confirmedVersion = null)?.disclaimer?.textForLanguage(language)

    private fun disclaimer(version: String) =
        OrganizationDisclaimer(de = "Deutscher Hinweis", en = "English notice", version = version)

    private fun organization(disclaimer: OrganizationDisclaimer?) = Organization(
        id = "studip.example.org",
        displayName = "Universität Musterstadt",
        shortTitle = "UMS",
        host = "studip.example.org",
        jsonApiBaseUrl = "https://studip.example.org/jsonapi.php/v1",
        oauth2AuthorizeUrl = "https://studip.example.org/dispatch.php/api/oauth2/authorize",
        oauth2TokenUrl = "https://studip.example.org/jsonapi.php/v1/app-connect/token",
        oauth2ClientId = "7",
        oauth2RedirectUri = "de.studapp2.open:/oauth2/callback",
        iconUrl = null,
        webHomeUrl = "https://studip.example.org/",
        disclaimer = disclaimer,
    )
}
