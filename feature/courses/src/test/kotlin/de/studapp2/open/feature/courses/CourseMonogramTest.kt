// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CourseMonogramTest {
    @Test
    fun `takes the first letters of the first two words`() {
        assertEquals("EI", courseMonogram("Einführung in die Medieninformatik"))
        assertEquals("DI", courseMonogram("Datenbanksysteme II"))
    }

    @Test
    fun `folds diacritics and upper-cases`() {
        assertEquals("UA", courseMonogram("übung analysis"))
    }

    @Test
    fun `splits at dashes and runs of spaces`() {
        assertEquals("MP", courseMonogram("Mathe\u2013Propädeutikum"))
        assertEquals("AB", courseMonogram("  Alpha   Beta "))
    }

    @Test
    fun `one word gives one letter and nothing gives a question mark`() {
        assertEquals("S", courseMonogram("Softwaretechnik"))
        assertEquals("?", courseMonogram("   "))
    }
}
