// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** A Stud.IP locale becomes one of the languages the app ships, or nothing. */
class AppLanguageTest {

    @Test
    fun `German and English locales map to their base language`() {
        assertEquals("de", AppLanguage.fromStudIpLocale("de_DE"))
        assertEquals("de", AppLanguage.fromStudIpLocale("de-AT"))
        assertEquals("en", AppLanguage.fromStudIpLocale("en_GB"))
        assertEquals("en", AppLanguage.fromStudIpLocale("EN-us"))
        assertEquals("en", AppLanguage.fromStudIpLocale("en"))
    }

    @Test
    fun `languages the app does not ship and blank values map to nothing`() {
        listOf("fr_FR", "nl", "", "  ", "_DE", null).forEach { assertNull(AppLanguage.fromStudIpLocale(it), it) }
    }
}
