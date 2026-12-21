// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** Mirrors the iOS EventTitleCleaner examples 1:1. */
class EventTitleCleanerTest {

    @Test
    fun `strips the course code but keeps the type prefix`() {
        assertEquals(
            "Praktikum: Diskrete Mathematik I",
            EventTitleCleaner.clean("Praktikum: MASS26.774 Diskrete Mathematik I"),
        )
        assertEquals(
            "Vorlesung: Logik – Vertiefung",
            EventTitleCleaner.clean("Vorlesung: TISS26.413 Logik – Vertiefung"),
        )
    }

    @Test
    fun `strips a leading course code with no type prefix`() {
        assertEquals("Diskrete Mathematik", EventTitleCleaner.clean("MASS26.774 Diskrete Mathematik"))
    }

    @Test
    fun `leaves titles without a course code unchanged`() {
        assertEquals("Sondertermin: Klausur", EventTitleCleaner.clean("Sondertermin: Klausur"))
        assertEquals("Diskrete Mathematik", EventTitleCleaner.clean("Diskrete Mathematik"))
    }

    @Test
    fun `extracts the course code for the export column`() {
        assertEquals("MASS26.774", EventTitleCleaner.courseCode("Praktikum: MASS26.774 Diskrete Mathematik I"))
        assertEquals("TISS26.413", EventTitleCleaner.courseCode("TISS26.413 Logik – Vertiefung"))
        assertEquals(null, EventTitleCleaner.courseCode("Sondertermin: Klausur"))
    }
}
