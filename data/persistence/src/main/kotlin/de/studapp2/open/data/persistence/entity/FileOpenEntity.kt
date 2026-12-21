// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Client-side "last opened" stamp per file, kept in its own table so it survives
 * the DELETE+INSERT reconcile of [FileRefEntity] on every folder re-sync. Drives
 * the "opened" recent-files section (the server carries no such signal, mirroring
 * the iOS locally-tracked `lastOpenedAt`).
 */
@Entity(tableName = "file_opens", indices = [Index("orgId")])
data class FileOpenEntity(@PrimaryKey val fileId: String, val orgId: String, val openedAt: Long)
