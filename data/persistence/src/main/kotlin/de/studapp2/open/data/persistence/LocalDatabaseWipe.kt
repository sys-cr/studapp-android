// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Clears every Room table, off the main thread.
 *
 * Room asserts it is not on the main thread before clearing, so calling
 * [androidx.room.RoomDatabase.clearAllTables] straight from a view-model scope
 * throws instead of wiping – and a call site that swallows exceptions then
 * reports a successful sign-out while the cached data is still there. Owning
 * the dispatcher hop here makes every call site correct by construction.
 *
 * Failures are propagated, never swallowed: a wipe that did not happen must be
 * visible to the caller.
 */
suspend fun AppDatabase.clearAllTablesOffMain() {
    withContext(Dispatchers.IO) {
        clearAllTables()
        // Room deletes the rows and vacuums, but in WAL mode the old pages – the
        // deleted rows in plain text – stay in the `-wal` file until SQLite
        // happens to overwrite them, so a signed-out account's data was still
        // on disk. A truncating checkpoint moves the vacuumed pages into the
        // database file and empties the WAL. A no-op for an in-memory database.
        openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
    }
}
