// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.login

import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.repository.SessionStateRepository

/**
 * Debug builds only: enters the main shell for [org] with a token-less session,
 * so design and navigation can be checked without an OAuth client for the
 * instance. Data screens show their empty or error states. Release builds do not
 * contain this file.
 */
suspend fun SessionStateRepository.enterDemoSession(
    org: Organization,
    nowEpochSeconds: Long = System.currentTimeMillis() / 1000,
) {
    save(
        SessionState(
            orgId = org.id,
            subClaim = null,
            loggedInAt = nowEpochSeconds,
            lastForegroundAt = nowEpochSeconds,
            jsonApiBaseUrl = org.jsonApiBaseUrl,
            orgDisplayName = org.displayName,
        ),
    )
}
