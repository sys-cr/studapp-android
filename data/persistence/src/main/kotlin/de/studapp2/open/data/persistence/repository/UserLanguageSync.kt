// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.jsonapi.UserLanguageClient
import de.studapp2.open.data.jsonapi.withoutProblemNotices

/**
 * Reads the signed-in person's Stud.IP profile language – only when the stored
 * discovery snapshot names the `userLanguage` route – and stores the matching
 * app language in [AppPreferences], whether or not the app follows it. A site
 * without the feature, a failed request or a language the app does not ship
 * leaves the stored value as it was.
 */
class UserLanguageSync(
    private val client: UserLanguageClient,
    private val organizations: OrganizationRepository,
    private val preferences: AppPreferences,
    private val orgId: String,
) {

    /** The app language now stored from the profile, or `null` when nothing new was read. */
    suspend fun refresh(): String? = suspendCatching {
        val route = organizations.getOrganizationById(orgId)?.userLanguageRoute ?: return@suspendCatching null
        // Runs unasked in the background; without an answer the stored language stays.
        withoutProblemNotices { client.appLanguage(route) }?.also { preferences.setStudIpLanguage(it) }
    }.getOrNull()
}
