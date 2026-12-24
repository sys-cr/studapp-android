// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.files

import android.content.Context
import android.provider.DocumentsContract
import de.studapp2.open.core.domain.SessionState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map

/** Authority of [StudIpDocumentsProvider], as declared in the manifest. */
internal fun documentsAuthority(context: Context): String = "${context.packageName}.documents"

/**
 * Tells the system file browser at every sign-in and sign-out to ask
 * [StudIpDocumentsProvider] for its roots again; it keeps the last answer
 * otherwise. Runs until cancelled.
 */
internal suspend fun followDocumentRoots(context: Context, session: Flow<SessionState?>) {
    val rootsUri = DocumentsContract.buildRootsUri(documentsAuthority(context))
    session.map { it?.orgId }
        .distinctUntilChanged()
        // The state at the start of the process is no change.
        .drop(1)
        // An unreadable session store is reported by the root screen.
        .catch { }
        .collect { context.contentResolver.notifyChange(rootsUri, null) }
}
