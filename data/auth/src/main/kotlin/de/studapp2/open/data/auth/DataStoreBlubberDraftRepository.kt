// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import de.studapp2.open.core.domain.blubber.BlubberPrivateChatDraft
import de.studapp2.open.core.repository.BlubberDraftRepository
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json

/**
 * [BlubberDraftRepository] in the app's preferences, next to the open
 * enrolments: at most one short text per organisation. An account-scoped key,
 * so [DataStoreAppPreferences.clearAccountScoped] removes it at sign-out.
 *
 * @param beforeSave Runs in the coroutine that stores the draft, so a sign-out
 *   can stop it before it wipes the preferences.
 */
class DataStoreBlubberDraftRepository(
    private val context: Context,
    private val beforeSave: suspend () -> Unit = {},
) : BlubberDraftRepository {
    private val json = Json { ignoreUnknownKeys = true }

    private fun key(orgId: String) = stringPreferencesKey(BLUBBER_DRAFT_PREFIX + orgId)

    /** A draft this build cannot read any more counts as none. */
    override suspend fun load(orgId: String): BlubberPrivateChatDraft? {
        val stored = context.appPrefsDataStore.data.first()[key(orgId)] ?: return null
        return runCatching { json.decodeFromString<BlubberPrivateChatDraft>(stored) }.getOrNull()
    }

    override suspend fun save(orgId: String, draft: BlubberPrivateChatDraft?) {
        beforeSave()
        context.appPrefsDataStore.edit { prefs ->
            if (draft == null) prefs -= key(orgId) else prefs[key(orgId)] = json.encodeToString(draft)
        }
    }

    override suspend fun update(orgId: String, draft: BlubberPrivateChatDraft) {
        beforeSave()
        context.appPrefsDataStore.edit { prefs ->
            if (key(orgId) in prefs) prefs[key(orgId)] = json.encodeToString(draft)
        }
    }
}
