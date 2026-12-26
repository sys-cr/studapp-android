// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.repository

import de.studapp2.open.core.domain.blubber.BlubberPrivateChatDraft

/** Keeps the one unfinished private chat of each organisation; it goes at sign-out and with the Blubber tile. */
interface BlubberDraftRepository {
    /** The unfinished chat of [orgId], `null` when there is none. */
    suspend fun load(orgId: String): BlubberPrivateChatDraft?

    /** Replaces the unfinished chat of [orgId]; `null` forgets it. */
    suspend fun save(orgId: String, draft: BlubberPrivateChatDraft?)

    /** Like [save], but only while an unfinished chat is stored: one that was removed stays removed. */
    suspend fun update(orgId: String, draft: BlubberPrivateChatDraft)
}
