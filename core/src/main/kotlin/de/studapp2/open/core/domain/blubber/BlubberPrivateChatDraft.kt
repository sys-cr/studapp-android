// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.blubber

import kotlinx.serialization.Serializable

/**
 * A private chat in the making, carried between attempts and kept on the
 * device until the chat is finished or the draft discarded.
 *
 * @property threadId Set once the channel exists on the server.
 * @property invited Set once the invitations went through.
 * @property sent Set once the server took the first message.
 * @property participants Who takes part besides the author.
 * @property message The first message; a chat without one is never created.
 * @property creation Set before the channel is requested, as its answer may get lost; null again
 *   when the server certainly created none.
 * @property messagePosted Set before the first message is posted; its answer may get lost.
 */
@Serializable
data class BlubberPrivateChatDraft(
    val threadId: String? = null,
    val invited: Boolean = false,
    val sent: Boolean = false,
    val participants: List<BlubberChatPerson>,
    val message: String,
    val creation: BlubberChatCreation? = null,
    val messagePosted: Boolean = false,
) {
    /**
     * Whether the server may hold [message] already, as the text of the channel
     * it was requested with. It stays as it is from then on: the retry finds
     * the channel and the message by it.
     */
    val messageFixed: Boolean get() = creation != null || threadId != null
}

/**
 * Somebody to invite, with just what the form shows again after a restart.
 *
 * @property id Stud.IP user id.
 * @property fullName Formatted full name.
 */
@Serializable
data class BlubberChatPerson(val id: String, val fullName: String)

/**
 * What tells the channel of an unanswered request from every other one.
 *
 * @property message The text it was requested with.
 * @property knownThreadIds Channels that existed before the first request.
 */
@Serializable
data class BlubberChatCreation(val message: String, val knownThreadIds: Set<String>)
