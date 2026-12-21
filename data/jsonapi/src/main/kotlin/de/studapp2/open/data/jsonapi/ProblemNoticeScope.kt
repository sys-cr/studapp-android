// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * Marks the requests of one block whose failures are not reported to the
 * person right away: because the caller may still recover
 * ([holdingProblemNotices]) or because nobody is watching
 * ([withoutProblemNotices]). Travels in the coroutine context, so it reaches
 * every request below, whichever client sends it.
 */
class ProblemNoticeScope internal constructor(
    private val keeps: Boolean,
    /**
     * The coroutines around the block. The block runs in a job of its own, but
     * its results are used outside it, so whoever tracks the callers of a
     * request has to know these as well.
     */
    val callers: List<Job>,
) : AbstractCoroutineContextElement(Key) {
    private val held = AtomicReference<(suspend () -> Unit)?>(null)
    internal fun take(report: suspend () -> Unit) {
        if (keeps) held.set(report)
    }

    internal suspend fun release() {
        held.getAndSet(null)?.let { reportProblem(it) }
    }

    companion object Key : CoroutineContext.Key<ProblemNoticeScope>
}

/** Runs [report] now, or leaves it to the scope around the calling request. */
internal suspend fun reportProblem(report: suspend () -> Unit) {
    val scope = currentCoroutineContext()[ProblemNoticeScope]
    if (scope == null) report() else scope.take(report)
}

/**
 * Runs [block], whose failures nobody has to be told: background work, or a
 * request with another way to the same goal behind it. An access refusal is
 * still acted on.
 */
suspend fun <T> withoutProblemNotices(block: suspend () -> T): T = withContext(noticeScope(keeps = false)) { block() }

/**
 * Runs [block], which may try more than once, and reports its last problem
 * only when it has failed for good: it throws, or [failed] says so of its result.
 */
suspend fun <T> holdingProblemNotices(failed: (T) -> Boolean = { false }, block: suspend () -> T): T {
    val scope = noticeScope(keeps = true)
    var succeeded = false
    return try {
        val result = withContext(scope) { block() }
        succeeded = !failed(result)
        result
    } catch (cancelled: CancellationException) {
        succeeded = true
        throw cancelled
    } finally {
        if (!succeeded) scope.release()
    }
}

private suspend fun noticeScope(keeps: Boolean): ProblemNoticeScope {
    val context = currentCoroutineContext()
    val callers = context[ProblemNoticeScope]?.callers.orEmpty() + listOfNotNull(context[Job])
    return ProblemNoticeScope(keeps, callers)
}
