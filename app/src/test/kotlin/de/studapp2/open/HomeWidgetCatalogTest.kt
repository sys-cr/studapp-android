// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.core.domain.HomeWidgetSetting
import de.studapp2.open.core.domain.MENSA_FEATURE
import de.studapp2.open.core.domain.MensaProvider
import de.studapp2.open.core.domain.MensaProviderKind
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.domain.blubber.BlubberCapability
import de.studapp2.open.core.domain.enabledMensaProvider
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The home editor only offers the mensa tile when the organisation provides a
 * usable mensa – the same registry gate the tile itself uses.
 */
class HomeWidgetCatalogTest {

    private val openMensa = MensaProvider(MensaProviderKind.OpenMensa, canteenIds = listOf(7))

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

    private fun catalogKeys(org: Organization, config: List<HomeWidgetSetting> = DEFAULT_HOME_WIDGETS) =
        config.homeWidgetCatalog(
            mensaAvailable = org.enabledMensaProvider != null,
            forumAvailable = isForumOverviewAvailable(org),
            blubberAvailable = BlubberCapability.isEnabled(org),
        ).map { it.key }

    @Test
    fun `the overview starts with the same four widgets as on iOS`() {
        // Courses and messages have a tab of their own; mensa and blubber
        // are opt-in. Everything else would make the first screen repeat
        // what the tab bar already offers.
        assertEquals(
            listOf("schedule", "announcements", "files", "pinned"),
            DEFAULT_HOME_WIDGETS.filter { it.visible }.map { it.key },
        )
    }

    @Test
    fun `every widget stays in the editor, visible or not`() {
        assertEquals(
            listOf("schedule", "announcements", "courses", "files", "messages", "pinned", "mensa", "blubber", "forum"),
            DEFAULT_HOME_WIDGETS.map { it.key },
        )
    }

    @Test
    fun `mensa is hidden without the mensa feature`() {
        assertFalse("mensa" in catalogKeys(site(setOf("courses"), openMensa)))
    }

    @Test
    fun `mensa is hidden without a presentable mensa link`() {
        assertFalse("mensa" in catalogKeys(site(setOf(MENSA_FEATURE), null)))
        assertFalse("mensa" in catalogKeys(site(setOf(MENSA_FEATURE), MensaProvider(MensaProviderKind.OpenMensa))))
    }

    @Test
    fun `mensa is offered with feature and link`() {
        assertTrue("mensa" in catalogKeys(site(setOf(MENSA_FEATURE), openMensa)))
    }

    @Test
    fun `other widgets are unaffected by the gate`() {
        val keys = catalogKeys(site(emptySet(), null))
        assertEquals(DEFAULT_HOME_WIDGETS.map { it.key }.filter { it !in setOf("mensa", "forum", "blubber") }, keys)
    }

    @Test
    fun `the chats are offered only where the site has Blubber`() {
        assertFalse("blubber" in catalogKeys(site(setOf("courses"), null)))
        assertTrue("blubber" in catalogKeys(site(setOf("blubber"), null)))
    }

    @Test
    fun `the forum is offered only where the app can read it`() {
        val org = site(setOf("forum"), null)
        assertTrue("forum" in catalogKeys(org))
        assertFalse("forum" in catalogKeys(site(emptySet(), null)))
        assertFalse("forum" in catalogKeys(org.copy(studipVersion = "6.0.3")))
    }

    @Test
    fun `a stored on setting for mensa is kept but not offered`() {
        val stored = DEFAULT_HOME_WIDGETS.map { if (it.key == "mensa") it.copy(visible = true) else it }
        assertFalse("mensa" in catalogKeys(site(emptySet(), null), stored))
        assertTrue(stored.single { it.key == "mensa" }.visible)
    }

    @Test
    fun `arranging puts the visible widgets in the new order and keeps the hidden ones after them`() {
        val config = listOf(
            HomeWidgetSetting("files", true),
            HomeWidgetSetting("mensa", true),
            HomeWidgetSetting("blubber", false),
            HomeWidgetSetting("schedule", true),
        )
        // Without a mensa at the site, only files and schedule are arranged.
        val arranged = config.arranged(listOf("schedule", "files"))
        assertEquals(listOf("schedule", "files", "mensa", "blubber"), arranged.map { it.key })
        assertTrue(arranged.single { it.key == "mensa" }.visible)
        assertFalse(arranged.single { it.key == "blubber" }.visible)
    }

    @Test
    fun `switching a widget changes only that widget`() {
        val switched = DEFAULT_HOME_WIDGETS.withVisibility("messages", true)
        assertEquals(DEFAULT_HOME_WIDGETS.map { it.key }, switched.map { it.key })
        assertEquals(
            listOf("schedule", "announcements", "files", "messages", "pinned"),
            switched.filter { it.visible }.map { it.key },
        )
    }
}
