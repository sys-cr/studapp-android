// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.repository

import de.studapp2.open.core.domain.AccessibilityMode
import de.studapp2.open.core.domain.CourseCardSetting
import de.studapp2.open.core.domain.HomeWidgetSetting
import de.studapp2.open.core.domain.PendingEnrolment
import de.studapp2.open.core.domain.ThemePreference
import kotlinx.coroutines.flow.Flow

/** Persisted app-level UI preferences (appearance, sync, language). */
interface AppPreferences {
    /** Selected appearance override. */
    val theme: Flow<ThemePreference>

    /** Persists the appearance override. */
    suspend fun setTheme(theme: ThemePreference)

    /** Id of the chosen colour scheme; `null` = the default (the school's scheme, else Aurora). */
    val colorSchemeId: Flow<String?>

    /** Persists the chosen colour scheme. */
    suspend fun setColorSchemeId(id: String)

    /** App-internal low-barrier accessibility mode (beyond the WCAG AA baseline). */
    val accessibilityMode: Flow<AccessibilityMode>

    /** Persists the accessibility mode. */
    suspend fun setAccessibilityMode(mode: AccessibilityMode)

    /** Home widget order + visibility . Empty list = caller uses its defaults. */
    val homeWidgets: Flow<List<HomeWidgetSetting>>

    /** Persists the Home widget order and visibility. */
    suspend fun setHomeWidgets(widgets: List<HomeWidgetSetting>)

    /**
     * Arrangement of the course page every course follows that has none of
     * its own. Empty list = caller uses its defaults.
     */
    val defaultCourseCards: Flow<List<CourseCardSetting>>

    /**
     * Arrangement of one course's page, empty when it follows the default.
     */
    fun courseCards(courseId: String): Flow<List<CourseCardSetting>>

    /** Persists one course's own arrangement. */
    suspend fun setCourseCards(courseId: String, cards: List<CourseCardSetting>)

    /**
     * Makes [cards] the arrangement every course follows and drops the ones
     * arranged for a single course.
     */
    suspend fun setDefaultCourseCards(cards: List<CourseCardSetting>)

    /** Drops one course's own arrangement; it follows the default again. */
    suspend fun resetCourseCards(courseId: String)

    /** Drops the default and every course's own arrangement. */
    suspend fun resetAllCourseCards()

    /** Pinned (teaching) course ids for the lecturer quick-access strip . */
    val pinnedCourseIds: Flow<List<String>>

    /** Persists the pinned course ids in display order. */
    suspend fun setPinnedCourseIds(ids: List<String>)

    /** Whether the app language follows the language set in the Stud.IP profile. */
    val followStudIpLanguage: Flow<Boolean>

    /** Persists whether the app language follows the Stud.IP profile. */
    suspend fun setFollowStudIpLanguage(enabled: Boolean)

    /**
     * The app language (`de`, `en`) last read from the Stud.IP profile, kept
     * whether or not [followStudIpLanguage] is on; `null` = never read.
     */
    val studIpLanguage: Flow<String?>

    /** Persists the app language read from the Stud.IP profile. */
    suspend fun setStudIpLanguage(language: String)

    /** Whether the app reminds before each session. Off by default. */
    val sessionRemindersEnabled: Flow<Boolean>

    /** Persists the session-reminder switch. */
    suspend fun setSessionRemindersEnabled(enabled: Boolean)

    /** Minutes before a session its reminder fires; `null` = the default. */
    val sessionReminderLeadMinutes: Flow<Int?>

    /** Persists the reminder lead time in minutes. */
    suspend fun setSessionReminderLeadMinutes(minutes: Int)

    /** Whether periodic background sync is enabled. */
    val backgroundSyncEnabled: Flow<Boolean>

    /** Persists the background-sync setting. */
    suspend fun setBackgroundSyncEnabled(enabled: Boolean)

    /** Whether local notifications about new content are enabled. */
    val notificationsEnabled: Flow<Boolean>

    /** Persists the notification setting. */
    suspend fun setNotificationsEnabled(enabled: Boolean)

    /** Epoch seconds of the last activity-stream poll (news-notification baseline); 0 = never. */
    val lastActivityPoll: Flow<Long>

    /** Persists the time of the last activity-stream poll in epoch seconds. */
    suspend fun setLastActivityPoll(epochSeconds: Long)

    /** Favourite mensa canteen id per organisation (carousel start page). */
    fun favoriteMensaId(orgId: String): Flow<Int?>

    /** Persists the favourite canteen for the organization. */
    suspend fun setFavoriteMensaId(orgId: String, canteenId: Int?)

    /** Personal Stud.IP iCal key per organisation – prefills the calendar-subscribe
     *  sheet so the user only enters it once. Read-only feed key, not an auth token. */
    fun icalKey(orgId: String): Flow<String?>

    /** Persists the iCal feed key for the organization. */
    suspend fun setIcalKey(orgId: String, key: String)

    /**
     * The courses of [orgId] whose enrolment is still open – signed up for on
     * the Stud.IP web page, waiting on a list, a draw or an admission. Newest
     * first, empty when none are followed.
     */
    fun pendingEnrolments(orgId: String): Flow<List<PendingEnrolment>>

    /** Replaces the open enrolments of [orgId]; an empty list forgets them. */
    suspend fun setPendingEnrolments(orgId: String, enrolments: List<PendingEnrolment>)

    /**
     * The operator-notice version the person last confirmed for [orgId], or
     * `null` when they confirmed none. Kept across sign-out so a re-login does
     * not re-prompt an unchanged notice; deleting all local data removes it.
     */
    fun confirmedDisclaimerVersion(orgId: String): Flow<String?>

    /** Records [version] as the confirmed operator-notice version for [orgId]. */
    suspend fun setConfirmedDisclaimerVersion(orgId: String, version: String)
}
