// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import de.studapp2.open.core.domain.Message

@Entity(
    tableName = "messages",
    indices = [Index("orgId"), Index("mkdate"), Index("isRead")],
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val orgId: String,
    val subject: String,
    val senderId: String?,
    val senderName: String?,
    val isRead: Boolean,
    val mkdate: Long,
) {
    // Body is not cached (privacy: data minimisation) – always empty from the
    // local store; fetched live when a message is opened.
    fun toDomain() = Message(
        id = id,
        orgId = orgId,
        subject = subject,
        body = "",
        senderId = senderId,
        senderName = senderName,
        isRead = isRead,
        mkdate = mkdate,
    )
}
