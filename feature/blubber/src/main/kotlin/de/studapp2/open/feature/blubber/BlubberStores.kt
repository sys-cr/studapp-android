// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import de.studapp2.open.core.repository.BlubberCommentRepository
import de.studapp2.open.core.repository.BlubberOutboxRepository
import de.studapp2.open.core.repository.BlubberThreadRepository

/**
 * The three local stores the chat screens read from, kept together so a screen
 * model takes one dependency for them instead of three.
 *
 * @property threads Channels and their client-local state.
 * @property comments The stored window of messages.
 * @property outbox Messages waiting to be delivered.
 */
data class BlubberStores(
    val threads: BlubberThreadRepository,
    val comments: BlubberCommentRepository,
    val outbox: BlubberOutboxRepository,
)
