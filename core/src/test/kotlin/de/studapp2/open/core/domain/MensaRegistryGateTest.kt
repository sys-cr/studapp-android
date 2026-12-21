// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** The mensa tile needs both the registry feature and a presentable `links.mensa`. */
class MensaRegistryGateTest {

    private val openMensa = MensaProvider(MensaProviderKind.OpenMensa, canteenIds = listOf(7, 8))

    private fun site(features: Set<String>, provider: MensaProvider?) = Organization(
        id = "studip.example.org",
        displayName = "Example",
        shortTitle = "EX",
        host = "studip.example.org",
        oauth2AuthorizeUrl = "https://studip.example.org/authorize",
        oauth2TokenUrl = "https://studip.example.org/token",
        oauth2ClientId = "client",
        oauth2RedirectUri = "de.studapp2.open:/oauth2redirect",
        iconUrl = null,
        webHomeUrl = null,
        features = features,
        mensaProvider = provider,
    )

    @Test
    fun `feature and link block present yields the provider`() {
        assertEquals(openMensa, site(setOf("courses", MENSA_FEATURE), openMensa).enabledMensaProvider)
    }

    @Test
    fun `missing registry feature hides the provider even with a link block`() {
        assertNull(site(setOf("courses"), openMensa).enabledMensaProvider)
        val link = MensaProvider(MensaProviderKind.Link, url = "https://x.example/m")
        assertNull(site(emptySet(), link).enabledMensaProvider)
    }

    @Test
    fun `missing or unusable link block yields nothing`() {
        assertNull(site(setOf(MENSA_FEATURE), null).enabledMensaProvider)
        assertNull(site(setOf(MENSA_FEATURE), MensaProvider(MensaProviderKind.OpenMensa)).enabledMensaProvider)
    }
}
