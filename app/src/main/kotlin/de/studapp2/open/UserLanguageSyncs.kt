// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.jsonapi.UserLanguageClient
import de.studapp2.open.data.persistence.repository.UserLanguageSync
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf

/**
 * The profile-language read of the signed-in [session], on the session's shared
 * JSON:API client. Asks nothing when the site's discovery lacks `userLanguage`.
 */
@Composable
internal fun rememberUserLanguageSync(session: SessionState): UserLanguageSync {
    val client: JsonApiClient = koinInject { parametersOf(session.jsonApiBaseUrl, session.orgId) }
    val organizations: OrganizationRepository = koinInject()
    val preferences: AppPreferences = koinInject()
    return remember(client, session.orgId) {
        UserLanguageSync(UserLanguageClient(client), organizations, preferences, session.orgId)
    }
}
