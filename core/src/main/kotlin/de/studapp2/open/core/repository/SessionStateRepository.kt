// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.repository

import de.studapp2.open.core.domain.SessionState
import kotlinx.coroutines.flow.Flow

/** Stores the persisted [SessionState] so the app can cold-start into the shell. */
interface SessionStateRepository {
    /**
     * Emits the current session, or null when signed out. Waits while the
     * stored session cannot be read, instead of failing.
     */
    fun observeSession(): Flow<SessionState?>

    /** Returns the current session, or null; throws when it cannot be read at the moment. */
    suspend fun currentSession(): SessionState?

    /**
     * True when the stored session turned out to be damaged and was dropped:
     * nobody is signed in, but tokens and data of the lost session are still on
     * the device. Holds until [clear] or [save].
     */
    suspend fun wasDamaged(): Boolean

    /** Persists [session] as the current session. */
    suspend fun save(session: SessionState)

    /** Removes the persisted session. */
    suspend fun clear()
}
