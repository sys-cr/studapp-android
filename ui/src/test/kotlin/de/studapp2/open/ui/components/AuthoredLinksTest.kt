// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/** Where a tapped link of an author leads, in the web view and in its text fallback. */
class AuthoredLinksTest {

    private val opened = mutableListOf<String>()

    private fun links(appScheme: String?) =
        AuthoredLinks(appScheme, { opened += "web $it" }, { opened += "app $it" })

    @Test
    fun `web links and links of the app each go their way`() {
        val links = links("studapp-file-open")
        links.open("https://example.org/a")
        links.open("HTTP://example.org/b")
        links.open("studapp-file-open:abc")
        assertEquals(
            listOf("web https://example.org/a", "web HTTP://example.org/b", "app studapp-file-open:abc"),
            opened,
        )
    }

    @Test
    fun `every other scheme and a link without one do nothing`() {
        listOf("tel:123", "market://details", "file:///sdcard/a", "/relative", "").forEach(links(null)::open)
        assertEquals(emptyList<String>(), opened)
    }
}
