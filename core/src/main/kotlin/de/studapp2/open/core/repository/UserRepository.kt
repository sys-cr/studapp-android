// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.repository

import de.studapp2.open.core.domain.UserProfile

/** Read contract for the authenticated user's profile (`/users/me`). */
interface UserRepository {
    /**
     * The current user's profile, or null on failure. Served from the session's
     * shared `/users/me` read; pass [refresh] where the user expects live data.
     */
    suspend fun fetchProfile(orgId: String, refresh: Boolean = false): UserProfile?

    /**
     * The profile as last read successfully on this device, or null if there is
     * none. No network: for showing the profile at once and offline.
     */
    suspend fun storedProfile(orgId: String): UserProfile?

    /**
     * Full-text user search (`GET /users?filter[search]=`, min 3 chars) for the
     * message composer. Throws when the search fails.
     */
    suspend fun searchUsers(query: String, orgId: String): List<UserProfile>
}

/** Who is reading: from the stored profile, so also offline, else from the server; null while neither knows. */
suspend fun UserRepository.readerId(orgId: String): String? =
    (storedProfile(orgId) ?: fetchProfile(orgId))?.id?.takeIf { it.isNotBlank() }
