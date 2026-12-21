// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class HomeWidgetSettingTest {
    private val defaults = listOf(
        HomeWidgetSetting("schedule", true),
        HomeWidgetSetting("announcements", true),
        HomeWidgetSetting("courses", true),
        HomeWidgetSetting("messages", true),
        HomeWidgetSetting("files", true),
        HomeWidgetSetting("mensa", false),
    )

    @Test
    fun `empty persisted config falls back to defaults`() {
        assertEquals(defaults, emptyList<HomeWidgetSetting>().mergedWithDefaults(defaults))
    }

    @Test
    fun `stale config gains widgets added after it was saved`() {
        val stale = listOf(
            HomeWidgetSetting("courses", true),
            HomeWidgetSetting("schedule", true),
            HomeWidgetSetting("announcements", true),
        )
        val merged = stale.mergedWithDefaults(defaults)
        assertEquals(
            listOf("courses", "schedule", "announcements", "messages", "files", "mensa"),
            merged.map { it.key },
        )
        // Appended widgets carry their default visibility (mensa stays opt-in).
        assertEquals(true, merged.first { it.key == "messages" }.visible)
        assertEquals(false, merged.first { it.key == "mensa" }.visible)
    }

    @Test
    fun `user order and visibility win over defaults`() {
        val custom = listOf(
            HomeWidgetSetting("files", true),
            HomeWidgetSetting("schedule", false),
            HomeWidgetSetting("mensa", true),
            HomeWidgetSetting("announcements", true),
            HomeWidgetSetting("courses", false),
            HomeWidgetSetting("messages", true),
        )
        assertEquals(custom, custom.mergedWithDefaults(defaults))
    }

    @Test
    fun `keys the app no longer knows are dropped`() {
        val withRelic = listOf(
            HomeWidgetSetting("schedule", true),
            HomeWidgetSetting("retired_widget", true),
        )
        val merged = withRelic.mergedWithDefaults(defaults)
        assertEquals(
            listOf("schedule", "announcements", "courses", "messages", "files", "mensa"),
            merged.map { it.key },
        )
    }
}
