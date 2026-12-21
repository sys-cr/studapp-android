// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * A Stud.IP news/announcement item.
 *
 * @property id Stud.IP news id.
 * @property title Headline.
 * @property content Body text as delivered by Stud.IP (may contain markup).
 * @property mkdate Creation time in epoch seconds.
 * @property expire Expiry time in epoch seconds, or null when it never expires.
 * @property authorId User id of the author, if known.
 * @property courseId Course the announcement belongs to, or null for global news.
 * @property orgId Organization the item was synced from.
 * @property isRead Whether the user has already read the item.
 */
data class Announcement(
    val id: String,
    val title: String,
    val content: String,
    val mkdate: Long,
    val expire: Long?,
    val authorId: String?,
    val courseId: String?,
    val orgId: String,
    var isRead: Boolean = false,
)
