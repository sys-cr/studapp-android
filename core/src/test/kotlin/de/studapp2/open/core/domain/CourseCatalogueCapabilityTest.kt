// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The catalogue is hidden only where the site switched it off explicitly. */
class CourseCatalogueCapabilityTest {

    private fun organization(features: Set<String> = emptySet(), switchedOff: Set<String> = emptySet()) =
        Organization(
            id = "studip.example.org",
            displayName = "Uni",
            shortTitle = "Uni",
            host = "studip.example.org",
            oauth2AuthorizeUrl = "https://studip.example.org/authorize",
            oauth2TokenUrl = "https://studip.example.org/token",
            oauth2ClientId = "7",
            oauth2RedirectUri = "de.studapp2.open:/oauth2/callback",
            iconUrl = null,
            webHomeUrl = null,
            features = features,
            switchedOff = switchedOff,
        )

    @Test
    fun `a site that announces the catalogue as false hides it`() {
        assertFalse(CourseCatalogueCapability.isAvailable(organization(switchedOff = setOf("courseCatalogue"))))
    }

    @Test
    fun `a site that does not name the catalogue keeps it`() {
        assertTrue(CourseCatalogueCapability.isAvailable(organization()))
        assertTrue(CourseCatalogueCapability.isAvailable(organization(switchedOff = setOf("blubber"))))
        assertTrue(CourseCatalogueCapability.isAvailable(organization(features = setOf("courseCatalogue"))))
    }

    @Test
    fun `an unknown site keeps the catalogue`() {
        assertTrue(CourseCatalogueCapability.isAvailable(null))
    }
}
