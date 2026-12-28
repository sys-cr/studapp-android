// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.settings

import de.studapp2.open.core.domain.ThemePreference
import de.studapp2.open.ui.theme.StudAppColorScheme
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

/** The short summaries on the settings root and where each row leads. */
class SettingsSummariesTest {

    @Test
    fun `every page row opens the page of the same name`() {
        SettingsPage.entries.forEach { page ->
            assertEquals(page.name, page.toSubScreen().name)
        }
    }

    @Test
    fun `the language summary names the source of the language`() {
        val following = SettingsUiState(followStudIpLanguage = true, studIpLanguageAvailable = true)
        assertEquals(R.string.settings_language_summary_studip, languageSummary(following, "de"))
        // A site that cannot tell the language leaves the app's own choice.
        assertEquals(R.string.settings_lang_de, languageSummary(following.copy(studIpLanguageAvailable = false), "de"))
        assertEquals(R.string.settings_lang_de, languageSummary(SettingsUiState(), "de"))
        assertEquals(R.string.settings_lang_en, languageSummary(SettingsUiState(), "en"))
        assertEquals(R.string.settings_language_summary_system, languageSummary(SettingsUiState(), "system"))
    }

    @Test
    fun `a permission withdrawn in the system settings turns the switches off and says why`() {
        val chosen = SettingsUiState(notificationsEnabled = true, sessionRemindersEnabled = true)
        val shown = chosen.withSystemPermission(allowed = false)
        assertEquals(false, shown.notificationsEnabled)
        assertEquals(false, shown.sessionRemindersEnabled)
        assertEquals(true, shown.notificationsRefused)
        assertEquals(true, shown.sessionRemindersRefused)
        assertEquals(chosen, chosen.withSystemPermission(allowed = true))
    }

    @Test
    fun `switches that are off stay off without a note`() {
        assertEquals(SettingsUiState(), SettingsUiState().withSystemPermission(allowed = false))
    }

    @Test
    fun `the note of a refusal goes once the system allows notifications`() {
        val refused = SettingsUiState(notificationsRefused = true, sessionRemindersRefused = true)
        assertEquals(refused, refused.withSystemPermission(allowed = false))
        assertEquals(SettingsUiState(), refused.withSystemPermission(allowed = true))
    }

    @Test
    fun `each appearance has its own label`() {
        val labels = ThemePreference.entries.map(::themeLabel)
        assertEquals(labels.size, labels.toSet().size)
    }

    @Test
    fun `every built-in scheme is named, an unknown id falls back to Aurora`() {
        val aurora = schemeNameRes(StudAppColorScheme.AURORA.id)
        StudAppColorScheme.choices(null).filter { it.id != StudAppColorScheme.AURORA.id }.forEach {
            assertNotEquals(aurora, schemeNameRes(it.id), it.id)
        }
        assertEquals(aurora, schemeNameRes("retired-scheme"))
    }
}
