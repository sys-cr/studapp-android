// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import kotlinx.serialization.Serializable

/**
 * The app check a site announced (discovery block `attestation`, app-connect
 * contract `attestation.md`): the site asks the app to prove that it is the
 * genuine Stud.App when connecting and at every token refresh. The app sends
 * nothing of the kind to a site without the block.
 *
 * @property mode [OBSERVE] (checked and counted, never refused; a device
 *   without a key may add one at a refresh) or [ENFORCE] (pairing, browser
 *   sign-in and refresh only with a valid proof).
 * @property challengeUrl Where the app fetches a one-time challenge, on the
 *   site's own origin.
 */
@Serializable
data class OrganizationAttestation(val mode: String, val challengeUrl: String) {
    val isObserve: Boolean get() = mode == OBSERVE

    companion object {
        const val OBSERVE = "observe"
        const val ENFORCE = "enforce"
        val MODES = setOf(OBSERVE, ENFORCE)
    }
}
