// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * One participant of a course (lecturer roster read). Built from
 * `GET /courses/{id}/memberships`: `label` → name, `permission` → role,
 * `user` relationship → id.
 *
 * @property id User id of the participant.
 * @property name Display name of the participant.
 * @property permission Stud.IP course role (`dozent`, `tutor`, `autor`, `user`).
 */
data class CourseMember(
    val id: String,
    val name: String,
    val permission: String,
    /**
     * Visible e-mail from the related user (server-side privacy-gated). `null`
     * when hidden or not visible to the lecturer. Only used in the CSV export,
     * never shown in the in-app roster.
     */
    val email: String? = null,
) {
    /** Roster sort weight: teachers first, then tutors, authors, students. */
    val roleRank: Int
        get() = when (permission) {
            "dozent" -> 0
            "tutor" -> 1
            "autor" -> 2
            else -> 3
        }
}
