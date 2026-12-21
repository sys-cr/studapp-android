// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.sync

import de.studapp2.open.data.persistence.dao.SyncStampDao
import de.studapp2.open.data.persistence.entity.SyncStampEntity

/** Resources that are fetched incrementally via `filter[updated_since]`. */
/**
 * A resource that is synced incrementally, with the period after which the
 * cache needs a complete pass again.
 *
 * Only a complete pass can notice that something was deleted on the server, so
 * the period is a trade between staleness and cost. News and events are cheap:
 * a handful of small pages, daily is free. A mailbox is not – every message
 * carries its full body, an account with 900 of them pages for the better part
 * of a minute, and Stud.IP refuses `filter[updated_since]` on the mailbox
 * routes, so there is no cheap delta to fall back on. Weekly for the complete
 * pass, with an early stop in between, is what makes a refresh affordable.
 */
enum class SyncResource(val key: String, val fullReconcileIntervalMillis: Long) {
    NEWS("news", DAILY_MILLIS),
    EVENTS("events", DAILY_MILLIS),
    MESSAGES("messages", WEEKLY_MILLIS),
}

private const val DAILY_MILLIS = 24L * 60 * 60 * 1000
private const val WEEKLY_MILLIS = 7L * 24 * 60 * 60 * 1000

/** Delta-sync state of one resource for one organization. Times are epoch ms. */
data class SyncStamp(val lastSuccessAt: Long? = null, val lastFullAt: Long? = null, val deltaRejected: Boolean = false)

/** Persistence of [SyncStamp]s, keyed by organization and resource. */
interface SyncStampStore {
    suspend fun read(orgId: String, resource: SyncResource): SyncStamp?

    suspend fun write(orgId: String, resource: SyncResource, stamp: SyncStamp)
}

/** Room-backed store; the sign-out wipe clears it along with every other table. */
class RoomSyncStampStore(private val dao: SyncStampDao) : SyncStampStore {

    override suspend fun read(orgId: String, resource: SyncResource): SyncStamp? = dao.find(orgId, resource.key)?.let {
        SyncStamp(lastSuccessAt = it.lastSuccessAt, lastFullAt = it.lastFullAt, deltaRejected = it.deltaRejected)
    }

    override suspend fun write(orgId: String, resource: SyncResource, stamp: SyncStamp) {
        dao.upsert(
            SyncStampEntity(
                orgId = orgId,
                resource = resource.key,
                lastSuccessAt = stamp.lastSuccessAt,
                lastFullAt = stamp.lastFullAt,
                deltaRejected = stamp.deltaRejected,
            ),
        )
    }
}
