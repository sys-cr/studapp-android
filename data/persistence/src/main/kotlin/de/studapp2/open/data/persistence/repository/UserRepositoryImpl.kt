// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.core.repository.UserRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.persistence.dao.UserProfileDao
import de.studapp2.open.data.persistence.entity.UserProfileEntity
import de.studapp2.open.data.persistence.toUserProfile
import kotlinx.coroutines.flow.take

class UserRepositoryImpl(
    private val jsonApiClient: JsonApiClient,
    private val profileDao: UserProfileDao? = null,
) : UserRepository {

    /**
     * The profile comes from the client's shared `/users/me` resource, so the
     * several places that want it (for example the profile
     * screen) cost one roundtrip per session rather than one each.
     * [refresh] forces a live re-read where the user asked for it. A profile
     * read successfully is stored for [storedProfile]; a failed read leaves
     * the stored one as it is.
     */
    override suspend fun fetchProfile(orgId: String, refresh: Boolean): UserProfile? {
        val profile = suspendCatching { jsonApiClient.currentUser(refresh)?.toUserProfile(orgId) }.getOrNull()
        if (profile != null && profileDao != null) {
            suspendCatching { profileDao.upsert(UserProfileEntity.from(profile)) }
        }
        return profile
    }

    override suspend fun storedProfile(orgId: String): UserProfile? =
        profileDao?.let { dao -> suspendCatching { dao.get(orgId)?.toDomain() }.getOrNull() }

    override suspend fun searchUsers(query: String, orgId: String): List<UserProfile> {
        val q = query.trim()
        if (q.length < 3) return emptyList() // server requires >= 3 chars
        val out = mutableListOf<UserProfile>()
        suspendCatching {
            jsonApiClient.paginate("/users", extraParams = mapOf("filter[search]" to q)) { res ->
                res.toUserProfile(orgId)
            }.take(2).collect { out.addAll(it) }
        }
        return out
    }
}
