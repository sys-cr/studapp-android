// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.core.domain.Organization
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

class HelpOverviewTest {

    private val site = siteWithFeatures("blubber")

    @Test
    fun `the overview lists the nine topics in the order of the iOS app`() {
        assertEquals(
            listOf(
                "home", "events", "files", "messages", "courses",
                "course_detail", "announcements", "chat", "profile",
            ),
            helpTopicTexts(site).map { it.first },
        )
    }

    @Test
    fun `every topic has its own title and text`() {
        val topics = helpTopicTexts(site)
        assertEquals(topics.size, topics.map { it.second }.toSet().size)
        assertEquals(topics.size, topics.map { it.third }.toSet().size)
    }

    @Test
    fun `the overview keeps to what the site offers`() {
        val topics = helpTopicTexts(siteWithFeatures(switchedOff = setOf("courseCatalogue")))
        assertFalse(topics.any { it.first == "chat" })
        assertEquals(R.string.courses_help_body_mine_only, topics.first { it.first == "courses" }.third)
    }
}

/** A site at example.org that announces [features] and says no to [switchedOff]. */
internal fun siteWithFeatures(vararg features: String, switchedOff: Set<String> = emptySet()) = Organization(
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
    features = features.toSet(),
    switchedOff = switchedOff,
)
