// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.content.Context
import android.util.Log
import de.studapp2.open.data.persistence.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** File name of the app's Room database. */
const val DATABASE_NAME = "studapp.db"

/**
 * Whether the local database opens. A damaged file or a failed migration
 * would otherwise crash every screen that reads the cache; the app shows a
 * recovery screen instead (as iOS does), whose only way forward is to delete
 * the local data.
 */
open class LocalStoreHealth(
    private val context: Context,
    private val database: () -> AppDatabase,
) {
    /** True when the database opens and is writable. */
    open suspend fun isReadable(): Boolean = withContext(Dispatchers.IO) {
        runCatching { database().openHelper.writableDatabase }
            .onFailure { Log.e(TAG, "Local database could not be opened: ${it.javaClass.simpleName}") }
            .isSuccess
    }

    /** Closes and deletes the database file; the next process start creates a new one. */
    open suspend fun reset(): Boolean = withContext(Dispatchers.IO) {
        runCatching { database().close() }
        context.deleteDatabase(DATABASE_NAME) || !context.getDatabasePath(DATABASE_NAME).exists()
    }

    private companion object {
        const val TAG = "LocalStoreHealth"
    }
}
