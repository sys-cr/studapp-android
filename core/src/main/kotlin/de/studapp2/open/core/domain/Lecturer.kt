// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * A teaching member of a course (lecturer), with the linked user id when known.
 *
 * @property userId Stud.IP user id, or null when not linked.
 * @property name Display name.
 */
data class Lecturer(
    val userId: String?,
    val name: String,
    /** Stud.IP course role – `dozent` or `tutor`. Drives the card grouping. */
    val permission: String = "dozent",
)
