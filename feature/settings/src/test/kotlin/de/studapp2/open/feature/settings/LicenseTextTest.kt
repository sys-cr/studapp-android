// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.settings

import de.studapp2.open.core.domain.LicenseDocument
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.io.FileNotFoundException

/** The licence viewer reads the bundled texts and degrades to a pointer when one is missing. */
class LicenseTextTest {

    @Test
    fun `a bundled text is read from its asset path`() {
        val opened = mutableListOf<String>()
        val text = readLicenseText(LicenseDocument.SupplementalTerms) { path ->
            opened += path
            "Additional Terms under Section 7 – ü".byteInputStream(Charsets.UTF_8)
        }

        assertEquals("Additional Terms under Section 7 – ü", text)
        assertEquals(listOf("licenses/SUPPLEMENTAL-TERMS.txt"), opened)
    }

    @Test
    fun `wrapped lines of a paragraph flow together`() {
        val text = "# Additional permission\n\nThe copyright holders give you\npermission to convey this program.\n" +
            "\n  1.    Attribution: shown\n  in the interface.\n  a) first\n  b) second\n"

        assertEquals(
            "Additional permission\n\nThe copyright holders give you permission to convey this program.\n\n" +
                "1. Attribution: shown in the interface.\na) first\nb) second",
            reflowLicenseText(text),
        )
    }

    @Test
    fun `the third-party notices are read from their asset path and keep their columns`() {
        val opened = mutableListOf<String>()
        val table = "THIRD-PARTY NOTICES\n===================\n\nComponent    Version  License\n" +
            "-----------  -------  ----------\nKotlin       2.2.10   Apache-2.0\n"
        val text = readLicenseText(LicenseDocument.ThirdPartyNotices) { path ->
            opened += path
            table.replace("\n", "\r\n").byteInputStream(Charsets.UTF_8)
        }

        assertEquals(listOf("licenses/THIRD-PARTY-NOTICES"), opened)
        assertEquals(table.trimEnd(), text)
    }

    @Test
    fun `a missing asset yields no text`() {
        assertNull(readLicenseText(LicenseDocument.Gpl) { throw FileNotFoundException(it) })
    }

    @Test
    fun `an empty asset yields no text`() {
        assertNull(readLicenseText(LicenseDocument.StoreException) { " \n".byteInputStream() })
    }

    @Test
    fun `every licence text has its own title`() {
        assertEquals(
            LicenseDocument.entries.size,
            LicenseDocument.entries.map { it.titleRes() }.toSet().size,
        )
    }
}
