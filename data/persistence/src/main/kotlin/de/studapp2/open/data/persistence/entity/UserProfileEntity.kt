// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import de.studapp2.open.core.domain.UserProfile

/**
 * The signed-in person's profile as last read from `/users/me`, one row per
 * site. Lets the profile card show at once and offline; account data, so it
 * lives in the account database and goes with the sign-out wipe. [roles] is
 * the comma-joined set of global permission levels.
 */
@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val orgId: String,
    val id: String,
    val username: String,
    val fullName: String,
    val firstName: String,
    val lastName: String,
    val email: String?,
    val avatarUrl: String?,
    val roles: String,
) {
    fun toDomain() = UserProfile(
        id = id,
        username = username,
        fullName = fullName,
        firstName = firstName,
        lastName = lastName,
        email = email,
        avatarUrl = avatarUrl,
        roles = roles.split(ROLE_SEPARATOR).filter { it.isNotBlank() }.toSet(),
        orgId = orgId,
    )

    companion object {
        private const val ROLE_SEPARATOR = ","

        fun from(profile: UserProfile) = UserProfileEntity(
            orgId = profile.orgId,
            id = profile.id,
            username = profile.username,
            fullName = profile.fullName,
            firstName = profile.firstName,
            lastName = profile.lastName,
            email = profile.email,
            avatarUrl = profile.avatarUrl,
            roles = profile.roles.sorted().joinToString(ROLE_SEPARATOR),
        )
    }
}
