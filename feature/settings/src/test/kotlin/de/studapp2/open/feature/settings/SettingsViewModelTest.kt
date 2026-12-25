// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.settings

import de.studapp2.open.core.domain.AccessibilityMode
import de.studapp2.open.core.domain.ThemePreference
import de.studapp2.open.core.repository.AppPreferences
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/** Settings persist every toggle and read back what is stored. */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val theme = MutableStateFlow(ThemePreference.System)
    private val followLanguage = MutableStateFlow(false)
    private val backgroundSync = MutableStateFlow(true)
    private val notifications = MutableStateFlow(true)
    private val accessibility = MutableStateFlow(AccessibilityMode.Standard)
    private val colorScheme = MutableStateFlow<String?>(null)
    private val reminders = MutableStateFlow(false)
    private val reminderLead = MutableStateFlow<Int?>(null)

    // A preference store that behaves like DataStore: a write is read back.
    private val prefs = mockk<AppPreferences>(relaxed = true) {
        every { theme } returns this@SettingsViewModelTest.theme
        every { followStudIpLanguage } returns followLanguage
        every { backgroundSyncEnabled } returns backgroundSync
        every { notificationsEnabled } returns notifications
        every { accessibilityMode } returns accessibility
        every { colorSchemeId } returns colorScheme
        every { sessionRemindersEnabled } returns reminders
        every { sessionReminderLeadMinutes } returns reminderLead
        coEvery { setTheme(any()) } answers { this@SettingsViewModelTest.theme.value = firstArg() }
        coEvery { setBackgroundSyncEnabled(any()) } answers { backgroundSync.value = firstArg() }
        coEvery { setNotificationsEnabled(any()) } answers { notifications.value = firstArg() }
        coEvery { setAccessibilityMode(any()) } answers { accessibility.value = firstArg() }
        coEvery { setFollowStudIpLanguage(any()) } answers { followLanguage.value = firstArg() }
        coEvery { setColorSchemeId(any()) } answers { colorScheme.value = firstArg() }
        coEvery { setSessionRemindersEnabled(any()) } answers { reminders.value = firstArg() }
        coEvery { setSessionReminderLeadMinutes(any()) } answers { reminderLead.value = firstArg() }
    }

    @BeforeEach
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `the screen reflects what is stored`() = runTest {
        theme.value = ThemePreference.Dark
        accessibility.value = AccessibilityMode.LowBarrier
        colorScheme.value = "forest"
        val vm = SettingsViewModel(prefs)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(
            SettingsUiState(
                theme = ThemePreference.Dark,
                backgroundSyncEnabled = true,
                notificationsEnabled = true,
                lowBarrierMode = true,
                colorSchemeId = "forest",
            ),
            vm.uiState.value,
        )
    }

    @Test
    fun `turning background sync off also turns notifications off`() = runTest {
        // Notifications are delivered by the background sync; without it they
        // would be a switch that does nothing.
        val vm = SettingsViewModel(prefs)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

        vm.setBackgroundSync(false)
        advanceUntilIdle()

        assertEquals(false, vm.uiState.value.backgroundSyncEnabled)
        assertEquals(false, vm.uiState.value.notificationsEnabled)
    }

    @Test
    fun `turning background sync on leaves notifications as they were`() = runTest {
        notifications.value = false
        backgroundSync.value = false
        val vm = SettingsViewModel(prefs)

        vm.setBackgroundSync(true)
        advanceUntilIdle()

        coVerify(exactly = 0) { prefs.setNotificationsEnabled(any()) }
        assertEquals(true, backgroundSync.value)
    }

    @Test
    fun `switching news on again reports only what comes from now on`() = runTest {
        notifications.value = false
        backgroundSync.value = false
        val vm = SettingsViewModel(prefs, nowSeconds = { NOW })

        vm.setBackgroundSync(true)
        vm.setNotifications(true)
        advanceUntilIdle()

        coVerify(exactly = 2) { prefs.setLastActivityPoll(NOW) }
        assertEquals(true, notifications.value)
    }

    @Test
    fun `a switch that is already on keeps the news baseline`() = runTest {
        val vm = SettingsViewModel(prefs, nowSeconds = { NOW })

        vm.setBackgroundSync(true)
        vm.setNotifications(true)
        vm.setNotifications(false)
        advanceUntilIdle()

        coVerify(exactly = 0) { prefs.setLastActivityPoll(any()) }
    }

    @Test
    fun `every switch is persisted`() = runTest {
        val vm = SettingsViewModel(prefs)

        vm.setTheme(ThemePreference.Light)
        vm.setFollowLanguage(true)
        vm.setNotifications(false)
        vm.setLowBarrierMode(true)
        vm.setColorScheme("glacier")
        advanceUntilIdle()

        assertEquals(ThemePreference.Light, theme.value)
        assertEquals(true, followLanguage.value)
        assertEquals(false, notifications.value)
        assertEquals(AccessibilityMode.LowBarrier, accessibility.value)
        assertEquals("glacier", colorScheme.value)

        vm.setLowBarrierMode(false)
        advanceUntilIdle()
        assertEquals(AccessibilityMode.Standard, accessibility.value)
    }

    @Test
    fun `refused notifications say so until the switch is used again`() = runTest {
        val vm = SettingsViewModel(prefs)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

        vm.setNotifications(enabled = false, requested = true)
        advanceUntilIdle()
        assertEquals(true, vm.uiState.value.notificationsRefused)
        assertEquals(false, vm.uiState.value.notificationsEnabled)

        // Switched off by the user: nothing was refused.
        vm.setNotifications(enabled = false)
        advanceUntilIdle()
        assertEquals(false, vm.uiState.value.notificationsRefused)
    }

    @Test
    fun `reminders store the choice and say when the permission was refused`() = runTest {
        val vm = SettingsViewModel(prefs)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

        vm.setSessionReminders(enabled = false, requested = true)
        advanceUntilIdle()
        assertEquals(true, vm.uiState.value.sessionRemindersRefused)
        assertEquals(false, vm.uiState.value.sessionRemindersEnabled)

        vm.setSessionReminders(enabled = true, requested = true)
        vm.setSessionReminderLead(60)
        advanceUntilIdle()
        assertEquals(false, vm.uiState.value.sessionRemindersRefused)
        assertEquals(true, vm.uiState.value.sessionRemindersEnabled)
        assertEquals(60, vm.uiState.value.sessionReminderLeadMinutes)
    }

    private companion object {
        const val NOW = 1_762_000_000L
    }
}
