// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.ui.theme.StudAppColorScheme
import kotlinx.coroutines.flow.flowOf
import org.koin.compose.koinInject

/**
 * The site's own scheme for [orgId], from the accent colour in the branding of
 * its stored discovery snapshot; `null` when signed out or when the site names
 * no valid colour. The snapshot goes with the local data at sign-out, so the
 * site's scheme does too.
 */
@Composable
internal fun rememberLocationColorScheme(orgId: String?): StudAppColorScheme? {
    val orgRepo: OrganizationRepository = koinInject()
    val orgs by remember(orgId) {
        if (orgId == null) flowOf(emptyList<Organization>()) else orgRepo.getOrganizations()
    }.collectAsStateWithLifecycle(emptyList())
    val accent = orgs.firstOrNull { it.id == orgId }?.accentColorHex
    return remember(accent) { StudAppColorScheme.location(accent?.let { if (it.startsWith("#")) it else "#$it" }) }
}

/** The scheme the app draws with: the user's choice, else the site's, else Aurora. */
@Composable
internal fun rememberActiveColorScheme(orgId: String?): StudAppColorScheme {
    val prefs: AppPreferences = koinInject()
    val selected by prefs.colorSchemeId.collectAsStateWithLifecycle(null)
    val location = rememberLocationColorScheme(orgId)
    return remember(selected, location) { StudAppColorScheme.resolve(selected, location) }
}
