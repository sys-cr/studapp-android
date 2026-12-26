// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * The values behind the app's legal notices: author and copyright year, which
 * the additional terms (GPL-3.0 section 7) require the notices to keep, the
 * licence and the website.
 */
class AppAttributionTest {

    @Test
    fun `the attribution names the author, the copyright year, the website and the licence`() {
        assertEquals("Bodo Steffen", AppAttribution.AUTHOR)
        assertEquals("2026", AppAttribution.COPYRIGHT_YEAR)
        assertEquals("https://studapp2.de", AppAttribution.WEBSITE_URL)
        assertEquals("GPL-3.0-or-later", AppAttribution.LICENSE_ID)
    }

    @Test
    fun `the from-app website carries the marker, adds the language and leaves the plain website clean`() {
        assertEquals("https://studapp2.de?from=app", AppAttribution.websiteFromApp(english = false))
        assertEquals("https://studapp2.de?from=app&lang=en", AppAttribution.websiteFromApp(english = true))
        assertEquals("https://studapp2.de", AppAttribution.WEBSITE_URL)
    }

    @Test
    fun `the licence, the additional terms, the store permission and the third-party texts are all shipped`() {
        assertEquals(
            listOf(
                "licenses/GPL-3.0-or-later.txt",
                "licenses/SUPPLEMENTAL-TERMS.txt",
                "licenses/LICENSE.STORE-EXCEPTION.md",
                "licenses/THIRD-PARTY-NOTICES",
                "licenses/COMPONENT-LICENSES.txt",
            ),
            LicenseDocument.entries.map { it.assetPath },
        )
    }
}
