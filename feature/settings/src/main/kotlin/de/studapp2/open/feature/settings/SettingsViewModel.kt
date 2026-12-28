// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.domain.AccessibilityMode
import de.studapp2.open.core.domain.ThemePreference
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.util.launchWrite
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn

/** UI state for the settings screen – all persisted preferences combined. */
data class SettingsUiState(
    val theme: ThemePreference = ThemePreference.System,
    val followStudIpLanguage: Boolean = false,
    val backgroundSyncEnabled: Boolean = true,
    val notificationsEnabled: Boolean = false,
    /** The last attempt to turn notifications on was refused by the permission. */
    val notificationsRefused: Boolean = false,
    val lowBarrierMode: Boolean = false,
    /** Chosen colour scheme; `null` = the default. */
    val colorSchemeId: String? = null,
    val sessionRemindersEnabled: Boolean = false,
    /** Reminder lead time in minutes; `null` = the default. */
    val sessionReminderLeadMinutes: Int? = null,
    /** The last attempt to turn reminders on was refused by the permission. */
    val sessionRemindersRefused: Boolean = false,
    /** The site tells the app its profile language (discovery feature `userLanguage`). */
    val studIpLanguageAvailable: Boolean = false,
) {
    /**
     * The state as shown while the system allows or forbids notifications,
     * which can change at any time in the Android settings: a forbidden switch
     * reads off and says why. The stored choice counts again once allowed.
     */
    fun withSystemPermission(allowed: Boolean): SettingsUiState = if (allowed) {
        copy(notificationsRefused = false, sessionRemindersRefused = false)
    } else {
        copy(
            notificationsEnabled = false,
            notificationsRefused = notificationsRefused || notificationsEnabled,
            sessionRemindersEnabled = false,
            sessionRemindersRefused = sessionRemindersRefused || sessionRemindersEnabled,
        )
    }
}

/** Drives the settings screen, persisting every toggle/picker to [AppPreferences]. */
class SettingsViewModel(
    private val prefs: AppPreferences,
    private val nowSeconds: () -> Long = { System.currentTimeMillis() / 1_000 },
) : ViewModel() {

    private val notificationsRefused = MutableStateFlow(false)

    private val baseState = combine(
        prefs.theme,
        prefs.followStudIpLanguage,
        prefs.backgroundSyncEnabled,
        prefs.notificationsEnabled,
        notificationsRefused,
    ) { theme, lang, bgSync, notifications, refused ->
        SettingsUiState(theme, lang, bgSync, notifications, refused)
    }

    private val remindersRefused = MutableStateFlow(false)

    private val reminders = combine(
        prefs.sessionRemindersEnabled,
        prefs.sessionReminderLeadMinutes,
        remindersRefused,
    ) { on, lead, refused -> Triple(on, lead, refused) }

    private val withoutReminders = combine(
        baseState,
        prefs.accessibilityMode,
        prefs.colorSchemeId,
    ) { base, mode, scheme ->
        base.copy(
            lowBarrierMode = mode == AccessibilityMode.LowBarrier,
            colorSchemeId = scheme,
        )
    }

    val uiState: StateFlow<SettingsUiState> = combine(withoutReminders, reminders) { state, (on, lead, refused) ->
        state.copy(sessionRemindersEnabled = on, sessionReminderLeadMinutes = lead, sessionRemindersRefused = refused)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun setTheme(theme: ThemePreference) = viewModelScope.launchWrite { prefs.setTheme(theme) }
    fun setFollowLanguage(enabled: Boolean) = viewModelScope.launchWrite { prefs.setFollowStudIpLanguage(enabled) }
    fun setBackgroundSync(enabled: Boolean) = viewModelScope.launchWrite {
        if (enabled && !prefs.backgroundSyncEnabled.first()) resetNewsBaseline()
        prefs.setBackgroundSyncEnabled(enabled)
        // Notifications require background sync – turn them off when it goes off.
        if (!enabled) prefs.setNotificationsEnabled(false)
    }

    /**
     * Stores the notification switch. [requested] marks the answer to a request
     * to turn them on, so a refused permission can say why the switch stayed off.
     */
    fun setNotifications(enabled: Boolean, requested: Boolean = false) = viewModelScope.launchWrite {
        notificationsRefused.value = requested && !enabled
        if (enabled && !prefs.notificationsEnabled.first()) resetNewsBaseline()
        prefs.setNotificationsEnabled(enabled)
    }

    /**
     * News are reported from now on: while the poll was off, nothing advanced
     * its last run, and the first run after switching on would otherwise
     * report everything since then at once.
     */
    private suspend fun resetNewsBaseline() = prefs.setLastActivityPoll(nowSeconds())

    /**
     * Stores the reminder switch. [requested] marks the answer to a request to
     * turn them on, so a refused permission can say why the switch stayed off.
     */
    fun setSessionReminders(enabled: Boolean, requested: Boolean = false) = viewModelScope.launchWrite {
        remindersRefused.value = requested && !enabled
        prefs.setSessionRemindersEnabled(enabled)
    }
    fun setSessionReminderLead(minutes: Int) = viewModelScope.launchWrite {
        prefs.setSessionReminderLeadMinutes(minutes)
    }
    fun setColorScheme(id: String) = viewModelScope.launchWrite { prefs.setColorSchemeId(id) }
    fun setLowBarrierMode(enabled: Boolean) = viewModelScope.launchWrite {
        prefs.setAccessibilityMode(if (enabled) AccessibilityMode.LowBarrier else AccessibilityMode.Standard)
    }
}
