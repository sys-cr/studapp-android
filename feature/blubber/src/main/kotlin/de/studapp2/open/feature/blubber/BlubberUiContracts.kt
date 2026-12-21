// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberOutboxItem
import de.studapp2.open.core.domain.blubber.BlubberThread

/**
 * Callbacks of the conversation list, grouped to keep the parameter list of
 * the stateless content small.
 *
 * @property onChannelClick Opens a channel.
 * @property onSearchChange Called as the search term changes.
 * @property onClearSearch Drops the search.
 * @property onRefresh Pull-to-refresh.
 * @property onNewChat Starts a new private chat.
 * @property onClose Leaves the chat surface.
 */
data class BlubberListActions(
    val onChannelClick: (BlubberThread) -> Unit,
    val onSearchChange: (String) -> Unit,
    val onClearSearch: () -> Unit,
    val onRefresh: () -> Unit,
    val onNewChat: () -> Unit,
    val onClose: () -> Unit,
)

/**
 * What a single message row can trigger.
 *
 * @property onEdit Starts editing one of the user's own messages.
 * @property onDelete Asks to delete one of the user's own messages.
 * @property onRetry Queues a rejected message again.
 * @property onDiscard Drops a rejected message.
 * @property onReport Reports someone else's message to the institution.
 * @property onHideAuthor Asks to hide someone else's messages on this device.
 */
data class BlubberRowCallbacks(
    val onEdit: (BlubberComment) -> Unit,
    val onDelete: (BlubberComment) -> Unit,
    val onRetry: (BlubberOutboxItem) -> Unit,
    val onDiscard: (BlubberOutboxItem) -> Unit,
    val onReport: (BlubberComment) -> Unit = {},
    val onHideAuthor: (BlubberComment) -> Unit = {},
)

/**
 * What a bubble needs to know about its surroundings.
 *
 * @property currentUserId Who is reading, so own messages sit on the other side.
 * @property mediaHost The institution's own host; pictures elsewhere stay unloaded.
 * @property canReport Whether the institution has an address reports can go to.
 */
data class BlubberBubbleContext(
    val currentUserId: String,
    val mediaHost: String,
    val canReport: Boolean = false,
)
