// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.repository.SessionStateRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.sessionDataStore by preferencesDataStore(name = "studapp_session")

/**
 * DataStore-backed [SessionStateRepository]. The session record contains no
 * secrets – the OAuth tokens live in [TokenStorage] (Keystore-sealed).
 */
class DataStoreSessionRepository(private val context: Context) : SessionStateRepository {

    private object Keys {
        val orgId = stringPreferencesKey("org_id")
        val subClaim = stringPreferencesKey("sub_claim")
        val loggedInAt = longPreferencesKey("logged_in_at")
        val lastForegroundAt = longPreferencesKey("last_foreground_at")
        val lastBackgroundedAt = longPreferencesKey("last_backgrounded_at")
        val jsonApiBaseUrl = stringPreferencesKey("json_api_base_url")
        val orgDisplayName = stringPreferencesKey("org_display_name")
    }

    override fun observeSession(): Flow<SessionState?> = context.sessionDataStore.data.map { prefs ->
        val orgId = prefs[Keys.orgId] ?: return@map null
        SessionState(
            orgId = orgId,
            subClaim = prefs[Keys.subClaim],
            loggedInAt = prefs[Keys.loggedInAt] ?: 0L,
            lastForegroundAt = prefs[Keys.lastForegroundAt] ?: 0L,
            lastBackgroundedAt = prefs[Keys.lastBackgroundedAt],
            jsonApiBaseUrl = prefs[Keys.jsonApiBaseUrl] ?: "",
            orgDisplayName = prefs[Keys.orgDisplayName] ?: "",
        )
    }

    override suspend fun currentSession(): SessionState? = observeSession().first()

    override suspend fun save(session: SessionState) {
        context.sessionDataStore.edit { prefs ->
            prefs[Keys.orgId] = session.orgId
            session.subClaim?.let { prefs[Keys.subClaim] = it }
            prefs[Keys.loggedInAt] = session.loggedInAt
            prefs[Keys.lastForegroundAt] = session.lastForegroundAt
            session.lastBackgroundedAt?.let { prefs[Keys.lastBackgroundedAt] = it }
            prefs[Keys.jsonApiBaseUrl] = session.jsonApiBaseUrl
            prefs[Keys.orgDisplayName] = session.orgDisplayName
        }
    }

    override suspend fun clear() {
        context.sessionDataStore.edit { it.clear() }
    }
}
