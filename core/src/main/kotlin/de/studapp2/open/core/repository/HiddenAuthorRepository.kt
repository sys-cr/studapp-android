// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.repository

import de.studapp2.open.core.domain.HiddenAuthor
import kotlinx.coroutines.flow.Flow

/** The people hidden on this device, per institution (see [HiddenAuthor]). */
interface HiddenAuthorRepository {
    /** Hidden people of an institution, most recently hidden first. */
    fun observe(orgId: String): Flow<List<HiddenAuthor>>

    /** Every hidden person of an institution, for the data export. */
    suspend fun all(orgId: String): List<HiddenAuthor>

    /** Hides [author]; hiding someone twice only refreshes the name. */
    suspend fun hide(author: HiddenAuthor)

    /** Shows the person's content again. */
    suspend fun unhide(authorId: String, orgId: String)
}
