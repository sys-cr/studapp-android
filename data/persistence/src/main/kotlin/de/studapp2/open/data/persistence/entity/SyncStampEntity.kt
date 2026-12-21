// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.entity

import androidx.room.Entity

/**
 * Delta-sync bookkeeping, one row per organization and resource. Lives in the
 * database so the sign-out wipe clears it together with the rows it describes.
 */
@Entity(tableName = "sync_stamps", primaryKeys = ["orgId", "resource"])
data class SyncStampEntity(
    val orgId: String,
    val resource: String,
    /** Start time (epoch ms) of the last fully successful sync. */
    val lastSuccessAt: Long?,
    /** Start time (epoch ms) of the last fully successful full fetch. */
    val lastFullAt: Long?,
    /** The server refused the `updated_since` filter for this resource. */
    val deltaRejected: Boolean,
)
