// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Keys of removed settings are dropped from an existing install; everything else stays. */
class RetiredPreferencesCleanupTest {

    private val theme = stringPreferencesKey("theme")
    private val backgroundSync = booleanPreferencesKey("background_sync_enabled")
    private val analytics = booleanPreferencesKey("analytics_enabled")
    private val deviceSearch = booleanPreferencesKey("device_search_enabled")

    @Test
    fun `the stored analytics switch is removed and the other settings are kept`() = runTest {
        val stored = preferencesOf(theme to "dark", backgroundSync to false, analytics to true)

        assertTrue(RetiredPreferencesCleanup.shouldMigrate(stored))
        val cleaned = RetiredPreferencesCleanup.migrate(stored)

        assertEquals(preferencesOf(theme to "dark", backgroundSync to false), cleaned)
    }

    @Test
    fun `the stored device-search switch is removed`() = runTest {
        val stored = preferencesOf(theme to "dark", deviceSearch to false)

        assertTrue(RetiredPreferencesCleanup.shouldMigrate(stored))
        assertEquals(preferencesOf(theme to "dark"), RetiredPreferencesCleanup.migrate(stored))
    }

    @Test
    fun `a store without retired keys is left alone`() = runTest {
        assertFalse(RetiredPreferencesCleanup.shouldMigrate(preferencesOf(theme to "light")))
        assertFalse(RetiredPreferencesCleanup.shouldMigrate(preferencesOf()))
    }
}
