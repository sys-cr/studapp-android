// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.content.Context
import androidx.datastore.core.DataMigration
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import de.studapp2.open.core.domain.AccessibilityMode
import de.studapp2.open.core.domain.CourseCardSetting
import de.studapp2.open.core.domain.HomeWidgetSetting
import de.studapp2.open.core.domain.PendingEnrolment
import de.studapp2.open.core.domain.ThemePreference
import de.studapp2.open.core.repository.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

internal val Context.appPrefsDataStore by preferencesDataStore(
    name = "studapp_app_prefs",
    // A damaged file costs the settings, not the start of the app.
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
    produceMigrations = { listOf(RetiredPreferencesCleanup) },
)

/**
 * Removes keys of settings the app no longer has, so no orphan value stays on
 * the device. DataStore runs it before the first read after an update; once
 * nothing retired is left, [shouldMigrate] is false and it costs one lookup.
 *
 * `analytics_enabled`: an opt-in switch for usage analytics that never had a
 * function – the app sends no analytics. `device_search_enabled`: the switch
 * for an on-device search index that nothing in the app queried; the index
 * itself is deleted by the app's start-up cleanup.
 */
internal object RetiredPreferencesCleanup : DataMigration<Preferences> {
    internal val RETIRED_KEYS = setOf("analytics_enabled", "device_search_enabled")

    override suspend fun shouldMigrate(currentData: Preferences): Boolean =
        currentData.asMap().keys.any { it.name in RETIRED_KEYS }

    override suspend fun migrate(currentData: Preferences): Preferences =
        currentData.toMutablePreferences().apply {
            currentData.asMap().keys.filter { it.name in RETIRED_KEYS }.forEach { remove(it) }
        }.toPreferences()

    override suspend fun cleanUp() = Unit
}

/** DataStore-backed [AppPreferences]. Defaults mirror the iOS settings defaults. */
class DataStoreAppPreferences(
    private val context: Context,
    private val icalKeyStore: IcalKeyStore,
) : AppPreferences {

    private object Keys {
        val theme = stringPreferencesKey("theme")
        val colorScheme = stringPreferencesKey("color_scheme")
        val sessionReminders = booleanPreferencesKey("session_reminders_enabled")
        val sessionReminderLead = intPreferencesKey("session_reminder_lead_minutes")
        val followLang = booleanPreferencesKey("follow_studip_language")
        val studIpLanguage = stringPreferencesKey("studip_language")
        val backgroundSync = booleanPreferencesKey("background_sync_enabled")
        val notifications = booleanPreferencesKey("notifications_enabled")
        val lastActivityPoll = longPreferencesKey("last_activity_poll")
        val homeWidgets = stringPreferencesKey("home_widgets")
        val pinnedCourses = stringPreferencesKey("pinned_courses")
        val accessibilityMode = stringPreferencesKey("accessibility_mode")

        /** Arrangement every course page follows without one of its own. */
        val defaultCourseCards = stringPreferencesKey(COURSE_CARDS_DEFAULT)

        /** Arrangement of one course's page; the course id follows the prefix. */
        fun courseCards(courseId: String) = stringPreferencesKey(COURSE_CARDS_PREFIX + courseId)
    }

    override val accessibilityMode: Flow<AccessibilityMode> =
        context.appPrefsDataStore.data.map {
            if (it[Keys.accessibilityMode] == "low_barrier") {
                AccessibilityMode.LowBarrier
            } else {
                AccessibilityMode.Standard
            }
        }

    override suspend fun setAccessibilityMode(mode: AccessibilityMode) {
        context.appPrefsDataStore.edit {
            it[Keys.accessibilityMode] = when (mode) {
                AccessibilityMode.LowBarrier -> "low_barrier"
                AccessibilityMode.Standard -> "standard"
            }
        }
    }

    override val theme: Flow<ThemePreference> =
        context.appPrefsDataStore.data.map {
            when (it[Keys.theme]) {
                "light" -> ThemePreference.Light
                "dark" -> ThemePreference.Dark
                else -> ThemePreference.System
            }
        }

    override suspend fun setTheme(theme: ThemePreference) {
        context.appPrefsDataStore.edit {
            it[Keys.theme] = when (theme) {
                ThemePreference.Light -> "light"
                ThemePreference.Dark -> "dark"
                ThemePreference.System -> "system"
            }
        }
    }

    override val colorSchemeId: Flow<String?> =
        context.appPrefsDataStore.data.map { it[Keys.colorScheme] }

    override suspend fun setColorSchemeId(id: String) {
        context.appPrefsDataStore.edit { it[Keys.colorScheme] = id }
    }

    override val sessionRemindersEnabled: Flow<Boolean> =
        context.appPrefsDataStore.data.map { it[Keys.sessionReminders] ?: false }

    override suspend fun setSessionRemindersEnabled(enabled: Boolean) {
        context.appPrefsDataStore.edit { it[Keys.sessionReminders] = enabled }
    }

    override val sessionReminderLeadMinutes: Flow<Int?> =
        context.appPrefsDataStore.data.map { it[Keys.sessionReminderLead] }

    override suspend fun setSessionReminderLeadMinutes(minutes: Int) {
        context.appPrefsDataStore.edit { it[Keys.sessionReminderLead] = minutes }
    }

    override val followStudIpLanguage: Flow<Boolean> =
        context.appPrefsDataStore.data.map { it[Keys.followLang] ?: false }

    override suspend fun setFollowStudIpLanguage(enabled: Boolean) {
        context.appPrefsDataStore.edit { it[Keys.followLang] = enabled }
    }

    override val studIpLanguage: Flow<String?> =
        context.appPrefsDataStore.data.map { it[Keys.studIpLanguage] }

    override suspend fun setStudIpLanguage(language: String) {
        context.appPrefsDataStore.edit { it[Keys.studIpLanguage] = language }
    }

    override val backgroundSyncEnabled: Flow<Boolean> =
        context.appPrefsDataStore.data.map { it[Keys.backgroundSync] ?: true }

    override suspend fun setBackgroundSyncEnabled(enabled: Boolean) {
        context.appPrefsDataStore.edit { it[Keys.backgroundSync] = enabled }
    }

    override val notificationsEnabled: Flow<Boolean> =
        context.appPrefsDataStore.data.map { it[Keys.notifications] ?: false }

    override suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.appPrefsDataStore.edit { it[Keys.notifications] = enabled }
    }

    override val lastActivityPoll: Flow<Long> =
        context.appPrefsDataStore.data.map { it[Keys.lastActivityPoll] ?: 0L }

    override suspend fun setLastActivityPoll(epochSeconds: Long) {
        context.appPrefsDataStore.edit { it[Keys.lastActivityPoll] = epochSeconds }
    }

    // Serialised as "key:0|1,key:0|1,…" preserving order. Empty/absent → empty list.
    override val homeWidgets: Flow<List<HomeWidgetSetting>> =
        context.appPrefsDataStore.data.map { prefs ->
            prefs[Keys.homeWidgets]?.split(",")?.mapNotNull { part ->
                val bits = part.split(":")
                val key = bits.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                HomeWidgetSetting(key, bits.getOrNull(1) != "0")
            } ?: emptyList()
        }

    override suspend fun setHomeWidgets(widgets: List<HomeWidgetSetting>) {
        context.appPrefsDataStore.edit {
            it[Keys.homeWidgets] = widgets.joinToString(",") { w -> "${w.key}:${if (w.visible) 1 else 0}" }
        }
    }

    override val defaultCourseCards: Flow<List<CourseCardSetting>> =
        context.appPrefsDataStore.data.map { decodeCourseCards(it[Keys.defaultCourseCards]) }

    override fun courseCards(courseId: String): Flow<List<CourseCardSetting>> =
        context.appPrefsDataStore.data.map { decodeCourseCards(it[Keys.courseCards(courseId)]) }

    override suspend fun setCourseCards(courseId: String, cards: List<CourseCardSetting>) {
        context.appPrefsDataStore.edit { it[Keys.courseCards(courseId)] = encodeCourseCards(cards) }
    }

    override suspend fun setDefaultCourseCards(cards: List<CourseCardSetting>) {
        context.appPrefsDataStore.edit { prefs ->
            prefs[Keys.defaultCourseCards] = encodeCourseCards(cards)
            // The new default is for every course, so the ones arranged on
            // their own give way instead of outliving it.
            prefs.removeCourseArrangements()
        }
    }

    override suspend fun resetCourseCards(courseId: String) {
        context.appPrefsDataStore.edit { it -= Keys.courseCards(courseId) }
    }

    override suspend fun resetAllCourseCards() {
        context.appPrefsDataStore.edit { prefs ->
            prefs -= Keys.defaultCourseCards
            prefs.removeCourseArrangements()
        }
    }

    override val pinnedCourseIds: Flow<List<String>> =
        context.appPrefsDataStore.data.map { prefs ->
            prefs[Keys.pinnedCourses]?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
        }

    override suspend fun setPinnedCourseIds(ids: List<String>) {
        context.appPrefsDataStore.edit { it[Keys.pinnedCourses] = ids.joinToString(",") }
    }

    // Open enrolments, keyed per organisation (dynamic key). A JSON list, not a
    // packed string: a row carries a free-text course title, which no separator
    // survives.
    private fun pendingEnrolmentsKey(orgId: String) = stringPreferencesKey(PENDING_ENROLMENTS_PREFIX + orgId)

    override fun pendingEnrolments(orgId: String): Flow<List<PendingEnrolment>> =
        context.appPrefsDataStore.data.map { prefs ->
            decodePendingEnrolments(prefs[pendingEnrolmentsKey(orgId)])
        }

    override suspend fun setPendingEnrolments(orgId: String, enrolments: List<PendingEnrolment>) {
        context.appPrefsDataStore.edit { prefs ->
            if (enrolments.isEmpty()) {
                prefs -= pendingEnrolmentsKey(orgId)
            } else {
                prefs[pendingEnrolmentsKey(orgId)] = prefsJson.encodeToString(enrolments)
            }
        }
    }

    // Favourite canteen, keyed per organisation (dynamic key).
    private fun favoriteMensaKey(orgId: String) = intPreferencesKey("favorite_mensa_$orgId")

    override fun favoriteMensaId(orgId: String): Flow<Int?> = context.appPrefsDataStore.data.map { prefs ->
        prefs[favoriteMensaKey(orgId)]
    }

    override suspend fun setFavoriteMensaId(orgId: String, canteenId: Int?) {
        context.appPrefsDataStore.edit { prefs ->
            val key = favoriteMensaKey(orgId)
            if (canteenId == null) prefs.remove(key) else prefs[key] = canteenId
        }
    }

    // Confirmed operator-notice version, keyed per organisation (dynamic key).
    // Deliberately not account-scoped: kept across sign-out so a re-login does
    // not re-prompt an unchanged notice; see [clearConfirmedDisclaimers].
    private fun disclaimerVersionKey(orgId: String) = stringPreferencesKey(DISCLAIMER_CONFIRMED_PREFIX + orgId)

    override fun confirmedDisclaimerVersion(orgId: String): Flow<String?> =
        context.appPrefsDataStore.data.map { it[disclaimerVersionKey(orgId)] }

    override suspend fun setConfirmedDisclaimerVersion(orgId: String, version: String) {
        context.appPrefsDataStore.edit { it[disclaimerVersionKey(orgId)] = version }
    }

    // Personal Stud.IP iCal key, kept encrypted per organisation.
    private val icalKeyChanges = MutableStateFlow(0)
    private val icalMigration = Mutex()

    @Volatile private var icalMigrated = false

    override fun icalKey(orgId: String): Flow<String?> = flow {
        ifKeystoreAnswers { migrateLegacyIcalKeys() }
        emitAll(icalKeyChanges.map { ifKeystoreAnswers { icalKeyStore.get(orgId) } })
    }.flowOn(Dispatchers.IO)

    override suspend fun setIcalKey(orgId: String, key: String) {
        withContext(Dispatchers.IO) {
            ifKeystoreAnswers {
                migrateLegacyIcalKeys()
                icalKeyStore.put(orgId, key)
            }
        }
        icalKeyChanges.update { it + 1 }
    }

    /** The kept key only saves asking for it again, so without the Keystore there is none for now. */
    private inline fun <T> ifKeystoreAnswers(use: () -> T): T? = try {
        use()
    } catch (_: KeystoreUnavailableException) {
        null
    }

    /**
     * Drops every preference that belongs to the signed-in account: the personal
     * Stud.IP iCal key (a read secret for the calendar, held in [icalKeyStore];
     * legacy plaintext copies are removed too), the pinned courses, the
     * home-widget layout, the activity-poll cursor, the favourite canteen, an
     * unfinished private chat and the language read from the Stud.IP profile.
     *
     * Device-level choices – theme, colour scheme, accessibility mode, device search, sync and
     * notification toggles – are deliberately kept. They are not data of the
     * account being removed, and resetting them would silently undo an
     * accessibility setting on every sign-out.
     */
    suspend fun clearAccountScoped() {
        withContext(Dispatchers.IO) { icalKeyStore.clear() }
        icalKeyChanges.update { it + 1 }
        context.appPrefsDataStore.edit { prefs ->
            prefs.asMap().keys
                .filter { isAccountScopedPreference(it.name) }
                .forEach { prefs -= it }
        }
    }

    private suspend fun migrateLegacyIcalKeys() {
        if (icalMigrated) return
        icalMigration.withLock {
            if (icalMigrated) return
            context.appPrefsDataStore.edit { prefs ->
                val plaintext = prefs.asMap().mapKeys { it.key.name }
                IcalKeyMigration.migrate(plaintext, icalKeyStore).forEach { prefs -= stringPreferencesKey(it) }
            }
            icalMigrated = true
        }
    }
}

/**
 * Forgets which operator notices were confirmed, for every site. Part of
 * deleting all local data only: the names of the sites are in the keys, but a
 * plain sign-out keeps them so an unchanged notice is not asked for again.
 */
suspend fun clearConfirmedDisclaimers(context: Context) {
    context.appPrefsDataStore.edit { prefs ->
        prefs.asMap().keys
            .filter { it.name.startsWith(DISCLAIMER_CONFIRMED_PREFIX) }
            .forEach { prefs -= it }
    }
}

/** Preference name prefix of one organisation's open enrolments. */
internal const val PENDING_ENROLMENTS_PREFIX = "pending_enrolments_"

/** Preference name prefix of one organisation's unfinished private chat. */
internal const val BLUBBER_DRAFT_PREFIX = "blubber_draft_"

/** Preference name prefix of one organisation's confirmed operator-notice version. */
internal const val DISCLAIMER_CONFIRMED_PREFIX = "disclaimer_confirmed_"

private val prefsJson = Json { ignoreUnknownKeys = true }

/**
 * A list this build can no longer read is a list it must not act on; dropping
 * it costs the person a notification, not a place in a course.
 */
private fun decodePendingEnrolments(raw: String?): List<PendingEnrolment> {
    if (raw.isNullOrEmpty()) return emptyList()
    return runCatching { prefsJson.decodeFromString<List<PendingEnrolment>>(raw) }.getOrDefault(emptyList())
}

/** Preference name of the arrangement every course page follows. */
internal const val COURSE_CARDS_DEFAULT = "course_cards_default"

/** Preference name prefix of one course's own arrangement. */
internal const val COURSE_CARDS_PREFIX = "course_cards_course_"

// Serialised like the home widgets: "key:0|1,key:0|1,…" preserving order.
private fun decodeCourseCards(raw: String?): List<CourseCardSetting> =
    raw?.split(",")?.mapNotNull { part ->
        val bits = part.split(":")
        val key = bits.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        CourseCardSetting(key, bits.getOrNull(1) != "0")
    } ?: emptyList()

private fun encodeCourseCards(cards: List<CourseCardSetting>): String =
    cards.joinToString(",") { "${it.key}:${if (it.visible) 1 else 0}" }

private fun MutablePreferences.removeCourseArrangements() {
    asMap().keys
        .filter { it.name.startsWith(COURSE_CARDS_PREFIX) }
        .forEach { this -= it }
}

private val ACCOUNT_SCOPED_PREFIXES =
    listOf(
        IcalKeyMigration.LEGACY_PREFIX,
        "favorite_mensa_",
        COURSE_CARDS_PREFIX,
        PENDING_ENROLMENTS_PREFIX,
        BLUBBER_DRAFT_PREFIX,
    )
private val ACCOUNT_SCOPED_NAMES = setOf(
    "pinned_courses",
    "home_widgets",
    "last_activity_poll",
    "studip_language",
    COURSE_CARDS_DEFAULT,
)

private fun isAccountScopedPreference(name: String): Boolean {
    if (name in ACCOUNT_SCOPED_NAMES) return true
    return ACCOUNT_SCOPED_PREFIXES.any { name.startsWith(it) }
}
