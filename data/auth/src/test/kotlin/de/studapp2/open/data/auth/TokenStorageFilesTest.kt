// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

class TokenStorageFilesTest {

    @Test
    fun `every org's token store is found, not only the ones opened in this process`() {
        val files = listOf(
            "studapp_tokens_org1.xml",
            "studapp_tokens_org2.xml",
            "studapp_tokens_org2.xml.bak",
            "studapp_ical_keys.xml",
            "WebViewChromiumPrefs.xml",
        )

        assertEquals(listOf("studapp_tokens_org1", "studapp_tokens_org2"), tokenPrefsNames(files))
    }

    @Test
    fun `a root site keeps its token file, a site below a path gets one without a separator`() {
        assertEquals("studapp_tokens_studip.example.org", tokenPrefsName("studip.example.org"))
        assertEquals("studapp_tokens_localhost:8032", tokenPrefsName("localhost:8032"))
        assertEquals("studapp_tokens_example.org~2Flehre~2FStud.IP_6", tokenPrefsName("example.org/lehre/Stud.IP_6"))
        // `~` may appear in a base path; escaping it keeps the names apart.
        assertNotEquals(tokenPrefsName("example.org/a~2Fb"), tokenPrefsName("example.org/a/b"))
        assertEquals("studapp_tokens_example.org~2Fa~7E2Fb", tokenPrefsName("example.org/a~2Fb"))
        val files = listOf(tokenPrefsName("example.org/studip") + ".xml")
        assertEquals(listOf(tokenPrefsName("example.org/studip")), tokenPrefsNames(files))
    }

    @Test
    fun `a token file names its organisation`() {
        listOf("studip.example.org", "example.org/lehre/Stud.IP_6", "example.org/a~2Fb", "example.org/~7E").forEach {
            assertEquals(it, tokenPrefsOrgId(tokenPrefsName(it)))
        }
    }
}
