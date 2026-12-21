// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * Persisted session for the signed-in institution.
 * Lets the app cold-start directly into the main shell instead of the login flow.
 * Mirrors the iOS SessionState.
 */
data class SessionState(
    /** Slug of the signed-in institution (Organization.id) – also the token store key. */
    val orgId: String,
    /** `sub` claim from the id_token, if the OAuth server delivers one. Usually null on Stud.IP. */
    val subClaim: String?,
    /** Epoch seconds when the user signed in. */
    val loggedInAt: Long,
    /** Epoch seconds of the last foreground transition. */
    val lastForegroundAt: Long,
    /** Epoch seconds of the last background transition, or null. */
    val lastBackgroundedAt: Long? = null,
    /** Base URL for JSON:API requests on this org. */
    val jsonApiBaseUrl: String,
    /** Display name snapshot so the shell can render before the directory reloads. */
    val orgDisplayName: String,
)
