// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.data.jsonapi.ProblemNoticeScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The coroutines that can still write personal data for the signed-in session,
 * so sign-out can stop them before it wipes.
 *
 * Without this a sync page, a file crawl or the search re-index that was already
 * underway kept going through the teardown and wrote its rows back after the
 * wipe – where the next person signing in to the same organisation saw them.
 *
 * Server data only enters the app through the JSON:API client, so the client's
 * token lookup enlists the calling coroutine ([enlistCurrent]); the bootstrap
 * sync, whose search re-index writes without a request, enlists itself. The
 * teardown then [endAndJoin]s: every enlisted coroutine is cancelled and waited
 * for, so a Room write already running finishes *before* the wipe instead of
 * after it, and one that has not started never does. While the teardown runs,
 * a newcomer is cancelled on enlisting. This covers every writer with one hook
 * instead of a generation check in each of the many DAO write paths.
 */
class SessionWork(private val cancelBackgroundWork: () -> Unit = {}) {
    private val jobs = mutableSetOf<Job>()
    private var ended = false

    /**
     * Enlists the calling coroutine, and the ones around it that are waiting for
     * a [ProblemNoticeScope] to hand them its results; cancels them instead while
     * a teardown runs.
     */
    suspend fun enlistCurrent() {
        val context = currentCoroutineContext()
        context[ProblemNoticeScope]?.callers?.forEach(::enlist)
        context[Job]?.let(::enlist)
        context.ensureActive()
    }

    /** Enlists [job] for the current session; cancels it while a teardown runs. */
    fun enlist(job: Job) {
        val refused = synchronized(jobs) {
            if (!ended && jobs.add(job)) {
                job.invokeOnCompletion { synchronized(jobs) { jobs.remove(job) } }
            }
            ended
        }
        if (refused) job.cancel()
    }

    /**
     * Cancels the scheduled background work and every enlisted coroutine, and
     * waits up to [timeoutMs] for the coroutines to finish. Returns false when
     * one is still running at the timeout.
     *
     * The caller must not itself be enlisted (it would wait for itself); the
     * teardown runs in a coroutine of its own that never calls the server.
     */
    suspend fun endAndJoin(timeoutMs: Long = JOIN_TIMEOUT_MS): Boolean {
        cancelBackgroundWork()
        val self = currentCoroutineContext()[Job]
        val running = synchronized(jobs) {
            ended = true
            jobs.filter { it !== self }
        }
        running.forEach { it.cancel() }
        return withTimeoutOrNull(timeoutMs) { running.forEach { it.join() } } != null
    }

    /**
     * Accepts new work again. Called once the teardown is complete: the tokens
     * are gone by then, so anything starting afterwards has nothing to fetch.
     */
    fun reopen() {
        synchronized(jobs) { ended = false }
    }

    internal companion object {
        // A Room write finishes in milliseconds and requests stop on cancellation;
        // the bound only keeps a stuck coroutine from blocking sign-out forever.
        const val JOIN_TIMEOUT_MS = 5_000L
    }
}
