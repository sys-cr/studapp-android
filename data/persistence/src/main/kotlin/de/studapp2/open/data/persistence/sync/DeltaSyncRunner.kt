// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.sync

import java.time.Instant
import java.time.temporal.ChronoUnit

/** Result of one aggregated fetch across all branches of a resource. */
data class SyncBatch<T>(
    val items: List<T>,
    /** At least one branch failed, so the items are incomplete. */
    val failed: Boolean,
    /** A branch was refused because the server does not accept `updated_since`. */
    val deltaRejected: Boolean,
    /**
     * A branch stopped once it had seen only rows it already held, so the items
     * are the newest ones rather than the whole collection. Like [failed] this
     * forbids reconciling, and it must not count as the periodic complete pass.
     */
    val stoppedEarly: Boolean = false,
)

/**
 * Decides between a delta and a full fetch, applies the result and advances the
 * stamp.
 *
 * - A delta fetch passes `filter[updated_since]` with the start time of the last
 *   fully successful run and only upserts: it cannot express deletions.
 * - A full fetch runs when there is no stamp yet, when the server refused the
 *   filter, or when the last full fetch is older than [fullReconcileIntervalMillis].
 *   Only a complete full fetch reconciles, i.e. removes rows the server no
 *   longer returns.
 * - The stamp advances only after a fully successful run and uses the time
 *   captured before the fetch started, so changes made during the fetch are
 *   picked up by the next run.
 *
 * Without a [store] every run is a full fetch and nothing is stamped.
 */
class DeltaSyncRunner(
    private val store: SyncStampStore?,
    private val clock: () -> Long = System::currentTimeMillis,
    // Overrides the period every resource carries. Only tests set it, to pin
    // one value instead of depending on which resource they happen to use.
    private val fullReconcileIntervalMillis: Long? = null,
) {

    /** Runs the sync of [resource]; false when a part of it could not be fetched. */
    suspend fun <T> run(
        orgId: String,
        resource: SyncResource,
        fetch: suspend (filter: Map<String, String>) -> SyncBatch<T>,
        apply: suspend (items: List<T>, reconcile: Boolean) -> Unit,
    ): Boolean {
        val startedAt = clock()
        val prior = store?.read(orgId, resource)
        val since = deltaSince(prior, startedAt, resource)
        var batch = fetch(since?.let { updatedSinceFilter(it) }.orEmpty())
        val rejected = prior?.deltaRejected == true || (since != null && batch.deltaRejected)
        // Decided on the first answer: a refused delta is retried without the
        // filter, and that retry *is* the full fetch. Reading `deltaRejected`
        // off the retry instead would report it as a delta.
        val fetchedEverything = since == null || batch.deltaRejected
        if (since != null && batch.deltaRejected) batch = fetch(emptyMap())
        // A run that stopped at the first page of known rows saw the newest
        // items, not all of them: it may neither delete nor reset the clock on
        // the periodic complete pass.
        val full = fetchedEverything && !batch.stoppedEarly

        apply(batch.items, full && !batch.failed)

        nextStamp(prior, startedAt, full, batch.failed, rejected)?.let { store?.write(orgId, resource, it) }
        return !batch.failed
    }

    /** The `updated_since` start for a delta fetch, or null when a full fetch is due. */
    fun deltaSince(stamp: SyncStamp?, now: Long, resource: SyncResource): Long? {
        if (stamp == null || stamp.deltaRejected) return null
        val lastSuccess = stamp.lastSuccessAt ?: return null
        if (now < lastSuccess) return null
        return if (fullReconcileDue(stamp, now, resource)) null else lastSuccess
    }

    /**
     * True when the cache is due a complete pass, so rows deleted on the server
     * disappear locally too.
     *
     * Asked separately from [deltaSince] because a resource whose delta filter
     * the server refuses has no `updated_since` to compute, yet still needs to
     * know whether this run may stop at the first page of familiar rows.
     */
    fun fullReconcileDue(stamp: SyncStamp?, now: Long, resource: SyncResource): Boolean {
        val lastFull = stamp?.lastFullAt ?: return true
        val interval = fullReconcileIntervalMillis ?: resource.fullReconcileIntervalMillis
        return now < lastFull || now - lastFull >= interval
    }

    /** Whether a run of [resource] may stop as soon as a page holds nothing new. */
    suspend fun mayStopEarly(orgId: String, resource: SyncResource): Boolean {
        val stamp = store?.read(orgId, resource)
        return !fullReconcileDue(stamp, clock(), resource)
    }

    private fun nextStamp(
        prior: SyncStamp?,
        startedAt: Long,
        full: Boolean,
        failed: Boolean,
        rejected: Boolean,
    ): SyncStamp? {
        val base = prior ?: SyncStamp()
        return when {
            !failed -> SyncStamp(
                lastSuccessAt = startedAt,
                lastFullAt = if (full) startedAt else base.lastFullAt,
                deltaRejected = rejected,
            )
            rejected && !base.deltaRejected -> base.copy(deltaRejected = true)
            else -> null
        }
    }

    companion object {
        const val UPDATED_SINCE_PARAM = "filter[updated_since]"

        /** ISO-8601 in seconds, rounded down so the window never skips a change. */
        fun updatedSinceFilter(since: Long): Map<String, String> {
            val stamp = Instant.ofEpochMilli(since).truncatedTo(ChronoUnit.SECONDS)
            return mapOf(UPDATED_SINCE_PARAM to stamp.toString())
        }
    }
}
