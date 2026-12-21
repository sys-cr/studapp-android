// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.content.Context
import java.io.File

/**
 * The on-device search index earlier versions kept: course, announcement and
 * file titles in an AppSearch `LocalStorage` database that nothing in the app
 * ever queried. Jetpack AppSearch keeps every `LocalStorage` database of an
 * app below `files/appsearch`, so deleting that directory removes it whole.
 *
 * Runs at every app start and in the sign-out teardown; once the directory is
 * gone it costs one lookup.
 */
internal object RetiredSearchIndex {
    private const val DIRECTORY = "appsearch"

    /** Deletes the index; true when nothing of it is left. */
    fun delete(context: Context): Boolean {
        val directory = File(context.filesDir, DIRECTORY)
        return !directory.exists() || directory.deleteRecursively()
    }
}
