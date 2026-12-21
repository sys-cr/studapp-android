// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.connect

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class OauthIssuerTest {

    @Test
    fun `an answer without iss is not foreign`() {
        // Stud.IP does not send the parameter, and the app has no issuer
        // metadata that would let it insist on one.
        for (issuer in listOf(null, "", "   ")) {
            assertFalse(OauthIssuer.isForeign(issuer, AUTHORIZE), "issuer=$issuer")
        }
    }

    @Test
    fun `the server the request went to is accepted, however it spells itself`() {
        for (issuer in listOf(
            "https://studip.example.de",
            "https://studip.example.de/",
            "https://studip.example.de:443/dispatch.php/api",
            "https://STUDIP.EXAMPLE.DE",
        )) {
            assertFalse(OauthIssuer.isForeign(issuer, AUTHORIZE), issuer)
        }
    }

    @Test
    fun `another host, scheme or port is another server`() {
        for (issuer in listOf(
            "https://evil.example",
            "https://sso.studip.example.de",
            "https://studip.example.de.evil.test",
            "http://studip.example.de",
            "https://studip.example.de:8443",
        )) {
            assertTrue(OauthIssuer.isForeign(issuer, AUTHORIZE), issuer)
        }
    }

    @Test
    fun `an iss that is no usable absolute url is refused, not ignored`() {
        for (issuer in listOf(
            "studip.example.de",
            "/dispatch.php",
            "https://studip.example.de@evil.example",
            "not a url",
            "https://",
        )) {
            assertTrue(OauthIssuer.isForeign(issuer, AUTHORIZE), issuer)
        }
    }

    @Test
    fun `an authorize url without a usable authority makes every issuer foreign`() {
        assertTrue(OauthIssuer.isForeign("https://studip.example.de", "not a url"))
    }

    private companion object {
        const val AUTHORIZE = "https://studip.example.de/dispatch.php/api/oauth2/authorize"
    }
}
