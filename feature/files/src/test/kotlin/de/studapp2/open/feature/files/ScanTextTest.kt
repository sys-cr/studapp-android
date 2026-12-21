// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import org.junit.Assert.assertEquals
import org.junit.Test

/** What the pages read from a scan become: one text, and a name for the file. */
class ScanTextTest {

    @Test
    fun `the pages keep their order and are separated by a blank line`() {
        assertEquals("Seite eins\n\nSeite zwei", joinScanPages(listOf("Seite eins", "Seite zwei")))
    }

    @Test
    fun `a page without text leaves no gap`() {
        assertEquals("Seite eins\n\nSeite drei", joinScanPages(listOf("Seite eins", "   \n ", "Seite drei")))
    }

    @Test
    fun `the lines inside a page stay as they are`() {
        assertEquals("Erste Zeile\nZweite Zeile", joinScanPages(listOf("\nErste Zeile\nZweite Zeile\n ")))
    }

    @Test
    fun `pages without any text read as nothing, not as blank lines`() {
        assertEquals("", joinScanPages(listOf(" ", "", "\n\n")))
    }

    @Test
    fun `both formats are named after the same scan`() {
        assertEquals("Scan-1800000000.pdf", scanFileName("pdf", 1_800_000_000L))
        assertEquals("Scan-1800000000.txt", scanFileName("txt", 1_800_000_000L))
    }
}
