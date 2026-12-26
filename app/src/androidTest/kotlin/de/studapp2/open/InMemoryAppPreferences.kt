// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.core.domain.AccessibilityMode
import de.studapp2.open.core.domain.CourseCardSetting
import de.studapp2.open.core.domain.HomeWidgetSetting
import de.studapp2.open.core.domain.PendingEnrolment
import de.studapp2.open.core.domain.ThemePreference
import de.studapp2.open.core.repository.AppPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

/** Preferences held in memory, so a test can open a page in a given state. */
class InMemoryAppPreferences(
    remindersOn: Boolean = false,
    reminderLeadMinutes: Int? = null,
) : AppPreferences {
    override val theme = MutableStateFlow(ThemePreference.System)
    override suspend fun setTheme(theme: ThemePreference) {
        this.theme.value = theme
    }

    override val colorSchemeId = MutableStateFlow<String?>(null)
    override suspend fun setColorSchemeId(id: String) {
        colorSchemeId.value = id
    }

    override val accessibilityMode = MutableStateFlow(AccessibilityMode.Standard)
    override suspend fun setAccessibilityMode(mode: AccessibilityMode) {
        accessibilityMode.value = mode
    }

    override val homeWidgets = MutableStateFlow<List<HomeWidgetSetting>>(emptyList())
    override suspend fun setHomeWidgets(widgets: List<HomeWidgetSetting>) {
        homeWidgets.value = widgets
    }

    override val defaultCourseCards = MutableStateFlow<List<CourseCardSetting>>(emptyList())
    private val cardsByCourse = mutableMapOf<String, MutableStateFlow<List<CourseCardSetting>>>()

    override fun courseCards(courseId: String): MutableStateFlow<List<CourseCardSetting>> =
        cardsByCourse.getOrPut(courseId) { MutableStateFlow(emptyList()) }

    override suspend fun setCourseCards(courseId: String, cards: List<CourseCardSetting>) {
        courseCards(courseId).value = cards
    }

    override suspend fun setDefaultCourseCards(cards: List<CourseCardSetting>) {
        defaultCourseCards.value = cards
        cardsByCourse.values.forEach { it.value = emptyList() }
    }

    override suspend fun resetCourseCards(courseId: String) {
        courseCards(courseId).value = emptyList()
    }

    override suspend fun resetAllCourseCards() {
        defaultCourseCards.value = emptyList()
        cardsByCourse.values.forEach { it.value = emptyList() }
    }

    override val pinnedCourseIds = MutableStateFlow<List<String>>(emptyList())
    override suspend fun setPinnedCourseIds(ids: List<String>) {
        pinnedCourseIds.value = ids
    }

    override val followStudIpLanguage = MutableStateFlow(false)
    override suspend fun setFollowStudIpLanguage(enabled: Boolean) {
        followStudIpLanguage.value = enabled
    }

    override val studIpLanguage = MutableStateFlow<String?>(null)
    override suspend fun setStudIpLanguage(language: String) {
        studIpLanguage.value = language
    }

    override val sessionRemindersEnabled = MutableStateFlow(remindersOn)
    override suspend fun setSessionRemindersEnabled(enabled: Boolean) {
        sessionRemindersEnabled.value = enabled
    }

    override val sessionReminderLeadMinutes = MutableStateFlow(reminderLeadMinutes)
    override suspend fun setSessionReminderLeadMinutes(minutes: Int) {
        sessionReminderLeadMinutes.value = minutes
    }

    override val backgroundSyncEnabled = MutableStateFlow(true)
    override suspend fun setBackgroundSyncEnabled(enabled: Boolean) {
        backgroundSyncEnabled.value = enabled
    }

    override val notificationsEnabled = MutableStateFlow(false)
    override suspend fun setNotificationsEnabled(enabled: Boolean) {
        notificationsEnabled.value = enabled
    }

    override val lastActivityPoll = MutableStateFlow(0L)
    override suspend fun setLastActivityPoll(epochSeconds: Long) {
        lastActivityPoll.value = epochSeconds
    }

    override fun favoriteMensaId(orgId: String): Flow<Int?> = flowOf(null)
    override suspend fun setFavoriteMensaId(orgId: String, canteenId: Int?) = Unit

    override fun icalKey(orgId: String): Flow<String?> = flowOf(null)
    override suspend fun setIcalKey(orgId: String, key: String) = Unit

    private val pending = MutableStateFlow<List<PendingEnrolment>>(emptyList())
    override fun pendingEnrolments(orgId: String): Flow<List<PendingEnrolment>> = pending
    override suspend fun setPendingEnrolments(orgId: String, enrolments: List<PendingEnrolment>) {
        pending.value = enrolments
    }

    private val confirmedDisclaimers = mutableMapOf<String, MutableStateFlow<String?>>()
    private fun disclaimerFlow(orgId: String) = confirmedDisclaimers.getOrPut(orgId) { MutableStateFlow(null) }
    override fun confirmedDisclaimerVersion(orgId: String): Flow<String?> = disclaimerFlow(orgId)
    override suspend fun setConfirmedDisclaimerVersion(orgId: String, version: String) {
        disclaimerFlow(orgId).value = version
    }
}
