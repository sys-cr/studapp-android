// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class HelpOverviewTest {

    @Test
    fun `the overview lists the nine topics in the order of the iOS app`() {
        assertEquals(
            listOf(
                "home", "events", "files", "messages", "courses",
                "course_detail", "announcements", "chat", "profile",
            ),
            helpTopicTexts().map { it.first },
        )
    }

    @Test
    fun `every topic has its own title and text`() {
        val topics = helpTopicTexts()
        assertEquals(topics.size, topics.map { it.second }.toSet().size)
        assertEquals(topics.size, topics.map { it.third }.toSet().size)
    }
}
