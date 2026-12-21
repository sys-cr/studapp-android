// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** The institution's logo loads from the instance's own host only. */
class InstitutionLogoTest {

    private fun organization(logo: String?, jsonApiBaseUrl: String = "https://studip.example.org/jsonapi.php/v1") =
        Organization(
            id = "studip.example.org",
            displayName = "Uni",
            shortTitle = "Uni",
            host = "studip.example.org",
            jsonApiBaseUrl = jsonApiBaseUrl,
            oauth2AuthorizeUrl = "https://studip.example.org/authorize",
            oauth2TokenUrl = "https://studip.example.org/token",
            oauth2ClientId = "7",
            oauth2RedirectUri = "de.studapp2.open:/oauth2/callback",
            iconUrl = logo,
            webHomeUrl = null,
        )

    @Test
    fun `a logo on the instance's host is shown`() {
        val logo = "https://studip.example.org/assets/logo.png"
        assertEquals(logo, organization(logo).institutionLogoUrl)
        assertEquals(logo, organization(logo, jsonApiBaseUrl = "").institutionLogoUrl, "the host stands in")
        assertEquals(
            "https://STUDIP.example.org/logo.png",
            organization("https://STUDIP.example.org/logo.png").institutionLogoUrl,
        )
    }

    @Test
    fun `a logo from elsewhere, over http or with credentials is not`() {
        listOf(
            "https://cdn.example.net/logo.png",
            "https://studip.example.org.evil.example/logo.png",
            "http://studip.example.org/logo.png",
            "https://user@studip.example.org/logo.png",
            "not a url",
        ).forEach { assertNull(organization(it).institutionLogoUrl, it) }
        assertNull(organization(null).institutionLogoUrl)
    }
}
