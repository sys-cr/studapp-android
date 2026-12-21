// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.repository

import de.studapp2.open.core.domain.SessionState
import kotlinx.coroutines.flow.Flow

/** Stores the persisted [SessionState] so the app can cold-start into the shell. */
interface SessionStateRepository {
    /** Emits the current session, or null when signed out. */
    fun observeSession(): Flow<SessionState?>

    /** Returns the current session synchronously (suspending read), or null. */
    suspend fun currentSession(): SessionState?

    /** Persists [session] as the current session. */
    suspend fun save(session: SessionState)

    /** Removes the persisted session. */
    suspend fun clear()
}
