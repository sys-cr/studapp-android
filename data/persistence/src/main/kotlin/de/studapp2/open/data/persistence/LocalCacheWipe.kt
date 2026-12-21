// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Deletes the named subdirectories of [root] recursively, off the main thread.
 *
 * Used by the sign-out / erase-all teardown for cache directories the app
 * shares personal content through. Missing directories are not an error.
 */
suspend fun deleteCacheDirectories(root: File, names: List<String>) {
    withContext(Dispatchers.IO) {
        names.forEach { File(root, it).deleteRecursively() }
    }
}
