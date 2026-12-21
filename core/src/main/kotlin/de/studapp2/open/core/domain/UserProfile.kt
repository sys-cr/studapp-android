// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * The authenticated user's profile fetched from /users/me.
 *
 * @property id Stud.IP user id.
 * @property username Login name.
 * @property fullName Formatted full name.
 * @property firstName Given name.
 * @property lastName Family name.
 * @property email E-mail address, if visible.
 * @property avatarUrl Avatar image URL, if any.
 * @property roles Global Stud.IP permission level(s), e.g. `autor` or `dozent`.
 * @property orgId Organization the profile belongs to.
 */
data class UserProfile(
    val id: String,
    val username: String,
    val fullName: String,
    val firstName: String,
    val lastName: String,
    val email: String?,
    val avatarUrl: String?,
    val roles: Set<String> = emptySet(),
    val orgId: String,
) {
    /** Up to two initials for an avatar stand-in; never empty. */
    val initials: String
        get() {
            val first = firstName.firstOrNull()?.toString().orEmpty()
            val last = lastName.firstOrNull()?.toString().orEmpty()
            return (first + last).ifBlank { fullName.take(2) }.ifBlank { username.take(2) }
                .uppercase().ifBlank { "?" }
        }
}
