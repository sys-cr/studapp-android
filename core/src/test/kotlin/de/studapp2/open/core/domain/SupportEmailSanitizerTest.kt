// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SupportEmailSanitizerTest {

    @Test
    fun `accepts plain institution addresses`() {
        assertEquals(
            "elearning@uni-beispiel.de",
            SupportEmailSanitizer.sanitized("elearning@uni-beispiel.de"),
        )
        assertEquals(
            "studip-support@rz.tu-sued.example",
            SupportEmailSanitizer.sanitized("  studip-support@rz.tu-sued.example  "),
        )
    }

    @Test
    fun `rejects absent or empty addresses`() {
        assertNull(SupportEmailSanitizer.sanitized(null))
        assertNull(SupportEmailSanitizer.sanitized(""))
        assertNull(SupportEmailSanitizer.sanitized("   "))
    }

    /**
     * A record whose address smuggles URI structure must be dropped whole:
     * encoded, it would still open a composer addressed somewhere else.
     */
    @Test
    fun `rejects mailto header injection`() {
        assertNull(SupportEmailSanitizer.sanitized("help@uni.de?bcc=attacker@evil.example"))
        assertNull(SupportEmailSanitizer.sanitized("help@uni.de&subject=Passwort"))
        assertNull(SupportEmailSanitizer.sanitized("help@uni.de,attacker@evil.example"))
        assertNull(SupportEmailSanitizer.sanitized("help@uni.de\nbcc:attacker@evil.example"))
        assertNull(SupportEmailSanitizer.sanitized("\"Support\" <help@uni.de>"))
    }

    @Test
    fun `rejects malformed addresses`() {
        assertNull(SupportEmailSanitizer.sanitized("uni-beispiel.de"))
        assertNull(SupportEmailSanitizer.sanitized("@uni-beispiel.de"))
        assertNull(SupportEmailSanitizer.sanitized("help@"))
        assertNull(SupportEmailSanitizer.sanitized("help@localhost"))
        assertNull(SupportEmailSanitizer.sanitized("help@uni."))
        assertNull(SupportEmailSanitizer.sanitized("help@uni.d"))
        assertNull(SupportEmailSanitizer.sanitized("a@b@uni-beispiel.de"))
        assertNull(SupportEmailSanitizer.sanitized("a".repeat(250) + "@uni.de"))
    }
}
