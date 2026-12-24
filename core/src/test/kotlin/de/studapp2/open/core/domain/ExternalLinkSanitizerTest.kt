// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ExternalLinkSanitizerTest {
    private val orgHost = "studip.uni-beispiel.de"

    @Test
    fun `accepts https on the org domain`() {
        assertTrue(ExternalLinkSanitizer.isAllowed("https://studip.uni-beispiel.de/x", orgHost))
    }

    @Test
    fun `accepts https on a sibling subdomain`() {
        assertTrue(ExternalLinkSanitizer.isAllowed("https://qis.uni-beispiel.de/q", orgHost))
    }

    @Test
    fun `a public second level is not the institution's domain`() {
        assertTrue(ExternalLinkSanitizer.isAllowed("https://www.tuwien.ac.at/x", "studip.tuwien.ac.at"))
        assertFalse(ExternalLinkSanitizer.isAllowed("https://www.univie.ac.at/x", "studip.tuwien.ac.at"))
        assertFalse(ExternalLinkSanitizer.isAllowed("https://evil.co.uk/", "studip.example.co.uk"))
        assertEquals("ac.at", ExternalLinkSanitizer.registrableDomain("ac.at"))
    }

    @Test
    fun `an address matches only itself`() {
        assertTrue(ExternalLinkSanitizer.isAllowed("https://10.0.0.1/x", "10.0.0.1"))
        assertFalse(ExternalLinkSanitizer.isAllowed("https://192.168.0.1/x", "10.0.0.1"))
    }

    @Test
    fun `rejects http`() {
        assertFalse(ExternalLinkSanitizer.isAllowed("http://studip.uni-beispiel.de/", orgHost))
        assertFalse(ExternalLinkSanitizer.isSafe("http://studip.uni-beispiel.de/"))
    }

    @Test
    fun `rejects foreign domain`() {
        assertFalse(ExternalLinkSanitizer.isAllowed("https://phishing.example.com/login", orgHost))
    }

    @Test
    fun `rejects embedded credentials`() {
        val url = "https://user:secret@studip.uni-beispiel.de/"
        assertFalse(ExternalLinkSanitizer.isSafe(url))
        assertFalse(ExternalLinkSanitizer.isAllowed(url, orgHost))
    }

    @Test
    fun `isSafe allows foreign https for the mensa link`() {
        val url = "https://www.studentenwerk-rostock.de/mensa"
        assertTrue(ExternalLinkSanitizer.isSafe(url))
        assertFalse(ExternalLinkSanitizer.isAllowed(url, orgHost))
    }

    @Test
    fun `allowedLinks drops foreign and suppresses mensa`() {
        val links = listOf(
            ExternalLink(ExternalLinkType.Mensa, url = "https://uni-beispiel.de/mensa"),
            ExternalLink(ExternalLinkType.Homepage, url = "https://uni-beispiel.de/"),
            ExternalLink(ExternalLinkType.Other, url = "https://evil.example.com/"),
        )
        val suppressed = ExternalLinkSanitizer.allowedLinks(links, orgHost, suppressMensa = true)
        assertEquals(listOf(ExternalLinkType.Homepage), suppressed.map { it.type })
        val kept = ExternalLinkSanitizer.allowedLinks(links, orgHost, suppressMensa = false)
        assertEquals(setOf(ExternalLinkType.Mensa, ExternalLinkType.Homepage), kept.map { it.type }.toSet())
    }

    @Test
    fun `link type fromWire maps known and drops unknown`() {
        assertEquals(ExternalLinkType.CampusManagement, ExternalLinkType.fromWire("campusManagement"))
        assertEquals(null, ExternalLinkType.fromWire("quantumPortal"))
    }

    @Test
    fun `mensa provider kind degrades unknown to none`() {
        assertEquals(MensaProviderKind.OpenMensa, MensaProviderKind.fromWire("openmensa"))
        assertEquals(MensaProviderKind.None, MensaProviderKind.fromWire("hologram"))
        assertEquals(MensaProviderKind.None, MensaProviderKind.fromWire(null))
    }

    @Test
    fun `the privacy policy goes to the privacy screen, not to the link list`() {
        val links = listOf(
            ExternalLink(ExternalLinkType.Homepage, url = "https://x.example.de/"),
            ExternalLink(ExternalLinkType.PrivacyPolicy, url = "https://x.example.de/datenschutz"),
        )
        val split = ExternalLinkSanitizer.institutionLinks(links, "x.example.de", suppressMensa = false)
        assertEquals(listOf(ExternalLinkType.Homepage), split.listed.map { it.type })
        assertEquals("https://x.example.de/datenschutz", split.privacyPolicyUrl)
    }

    @Test
    fun `without a privacy policy the link stays hidden`() {
        val links = listOf(ExternalLink(ExternalLinkType.Homepage, url = "https://x.example.de/"))
        val split = ExternalLinkSanitizer.institutionLinks(links, "x.example.de", suppressMensa = false)
        assertNull(split.privacyPolicyUrl)
    }

    @Test
    fun `a privacy policy from another host or over http is dropped`() {
        val links = listOf(
            ExternalLink(ExternalLinkType.PrivacyPolicy, url = "https://evil.example.com/datenschutz"),
            ExternalLink(ExternalLinkType.PrivacyPolicy, url = "http://x.example.de/datenschutz"),
        )
        val split = ExternalLinkSanitizer.institutionLinks(links, "x.example.de", suppressMensa = false)
        assertNull(split.privacyPolicyUrl)
    }

    @Test
    fun `the wire value privacyPolicy is understood`() {
        assertEquals(ExternalLinkType.PrivacyPolicy, ExternalLinkType.fromWire("privacyPolicy"))
    }
}
