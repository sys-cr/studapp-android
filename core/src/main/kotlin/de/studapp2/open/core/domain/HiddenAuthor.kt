// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * A person whose chat comments and messages this device no longer shows.
 *
 * Purely local: nothing is sent anywhere, the person is not told, and
 * Stud.IP itself keeps delivering their content – the app only filters it.
 * Scoped per institution, because a user id means nothing across two.
 *
 * @property name Display name at the time of hiding, so the settings list can
 *   show whom to unhide even when no comment of theirs is cached any more.
 * @property hiddenAt Epoch seconds.
 */
data class HiddenAuthor(
    val orgId: String,
    val authorId: String,
    val name: String,
    val hiddenAt: Long,
)
