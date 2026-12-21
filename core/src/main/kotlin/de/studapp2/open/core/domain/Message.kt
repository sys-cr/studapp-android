// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * A Stud.IP message (inbox/outbox item), mirroring the iOS `Message` domain type.
 * Messages are immutable except for [isRead], which can be flipped via PATCH.
 *
 * @property id Stud.IP message id.
 * @property orgId Organization the message was synced from.
 * @property subject Subject line.
 * @property body sanitized plain/HTML body text.
 * @property senderId sender user id, or null for system messages.
 * @property senderName display name of the sender, or null when unknown.
 * @property isRead whether the message has been read.
 * @property mkdate creation timestamp (epoch seconds).
 */
data class Message(
    val id: String,
    val orgId: String,
    val subject: String,
    val body: String,
    val senderId: String?,
    val senderName: String?,
    val isRead: Boolean,
    val mkdate: Long,
)
