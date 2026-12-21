// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.repository.SessionStateRepository
import de.studapp2.open.feature.login.enterDemoSession
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** Debug builds: the confirm step offers to enter the shell for the site with a token-less demo session. */
@Composable
internal fun rememberDemoLogin(): ((Organization) -> Unit)? {
    val sessions: SessionStateRepository = koinInject()
    val organizations: OrganizationRepository = koinInject()
    val scope = rememberCoroutineScope()
    return remember(sessions, organizations, scope) {
        { org ->
            scope.launch {
                organizations.save(org, etag = null)
                sessions.enterDemoSession(org)
            }
        }
    }
}
