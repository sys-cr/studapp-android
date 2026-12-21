// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.os.SystemClock
import de.studapp2.open.data.jsonapi.JsonApiServerProblem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shell-level sink for the one notice a failed app call earns: a server
 * error, or a plugin answer that says the app sent something wrong. Every
 * JSON:API client reports such a problem once at its request choke point; the
 * root shows [current] as a plain dialog the person can hand to support, with
 * the HTTP status, the app-connect code and the log reference. It never ends
 * the session, the request simply failed.
 *
 * One shared instance (a Koin `single`), so nothing has to be threaded through
 * the data layer to carry a transient notice.
 *
 * @param clock Milliseconds that only move forward.
 */
class ServerProblemReporter(private val clock: () -> Long = SystemClock::elapsedRealtime) {
    private val _current = MutableStateFlow<JsonApiServerProblem?>(null)

    /** The problem to show, or `null`. */
    val current: StateFlow<JsonApiServerProblem?> = _current.asStateFlow()

    /** When each kind of problem (status and code) was last shown. */
    private val shownAt = mutableMapOf<Pair<Int, String?>, Long>()

    /**
     * Records a problem for display. At most one is open at a time, and the
     * same status and code come up once in [QUIET_MS], so a server that keeps
     * failing does not answer every "OK" with the next dialog.
     */
    fun report(problem: JsonApiServerProblem): Unit = synchronized(shownAt) {
        if (_current.value != null) return
        val kind = problem.status to problem.code
        val now = clock()
        if (shownAt[kind]?.let { now - it < QUIET_MS } == true) return
        shownAt[kind] = now
        _current.value = problem
    }

    /** Clears the shown notice, so another problem can surface. */
    fun dismiss() {
        _current.value = null
    }

    /** Forgets everything at the end of a session. */
    fun clear() = synchronized(shownAt) {
        shownAt.clear()
        _current.value = null
    }

    internal companion object {
        /** How long the same problem stays quiet after it was shown. */
        const val QUIET_MS = 15 * 60 * 1_000L
    }
}
