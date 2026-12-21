// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import de.studapp2.open.core.repository.AppPreferences
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

/** The per-app language of the process. */
interface AppLocales {
    /** The language tag the app is set to; `null` = the device language. */
    val current: String?

    /** Sets the app language to [tag]; `null` returns to the device language. */
    fun set(tag: String?)
}

/**
 * The per-app language through the platform [LocaleManager] (API 33+, the
 * app's minimum). The system stores the choice and recreates the running
 * activities, so a change shows at once and survives restarts.
 */
class PlatformAppLocales(context: Context) : AppLocales {
    private val manager = context.getSystemService(LocaleManager::class.java)

    override val current: String?
        get() = manager?.applicationLocales?.takeIf { !it.isEmpty }?.get(0)?.language

    override fun set(tag: String?) {
        if (tag == current) return
        manager?.applicationLocales =
            if (tag == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
    }
}

/**
 * Keeps the app language in step with the Stud.IP profile while the person
 * asks for it ([AppPreferences.followStudIpLanguage]). The profile language
 * itself is read and stored elsewhere (`UserLanguageSync`); this only applies it.
 */
class AppLanguageFollower(
    private val preferences: AppPreferences,
    private val locales: AppLocales,
) {

    /**
     * Applies the stored profile language whenever following is on and one is
     * stored – at start and on every change of either. Never returns.
     */
    suspend fun run() {
        combine(preferences.followStudIpLanguage, preferences.studIpLanguage) { following, language ->
            language.takeIf { following }
        }
            .distinctUntilChanged()
            .filterNotNull()
            .collect(locales::set)
    }

    /**
     * The settings switch. Turning following off returns the app to the device
     * language, so the profile language does not stay behind as an override.
     */
    suspend fun setFollowing(enabled: Boolean) {
        preferences.setFollowStudIpLanguage(enabled)
        if (!enabled) locales.set(null)
    }

    /**
     * A language picked by hand ([tag], `null` = the device language) wins:
     * following stops, so the next profile read does not undo the choice.
     */
    suspend fun select(tag: String?) {
        if (preferences.followStudIpLanguage.first()) preferences.setFollowStudIpLanguage(false)
        locales.set(tag)
    }
}
