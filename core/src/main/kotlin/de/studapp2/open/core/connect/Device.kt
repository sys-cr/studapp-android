// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.connect

import de.studapp2.open.core.domain.Organization

/**
 * How this device introduces itself to a site's app-connect plugin, which
 * lists it on the person's "Stud.App connection" page.
 *
 * @property deviceId Random UUID, one per site, kept with the site's tokens.
 * @property name Model name shown in the device list and the confirmation mail.
 */
data class DeviceIdentity(
    val deviceId: String,
    val name: String,
    val platform: String = PLATFORM,
) {
    companion object {
        const val PLATFORM = "android"
    }
}

/** Why a pairing code was not redeemed. */
enum class PairingFailure {
    /** Unknown, expired or already used code (`invalid_grant`). */
    CodeRejected,

    /** The site has switched pairing off (`unsupported_grant_type`). */
    PairingOff,

    /** Too many failed attempts from this network (`429 slow_down`). */
    SlowDown,

    /** The site does not accept the app's client (`invalid_client`, plugin switched off). */
    ClientRejected,

    /** No answer: network, TLS or timeout. */
    Unreachable,

    /** Any other answer. */
    Failed,
}

/** A pairing code was not redeemed; [failure] says why. Carries no code. */
class PairingException(val failure: PairingFailure) : Exception("Pairing failed: $failure")

/** What the registration of the device after a browser sign-in came to. */
enum class RegistrationOutcome {
    /** The device is listed now. */
    Registered,

    /** The sign-in was listed already (409) – nothing left to do. */
    AlreadyRegistered,

    /** The site blocked the person for the app; another try does not help. */
    AccessBlocked,

    /** The site keeps admin and root accounts out of the app; another try does not help. */
    AccessPrivileged,

    /** The site requires the app check, which the sign-in did not carry; another try does not help. */
    AttestationRequired,

    /** Registration failed for good, or every retry failed. */
    Failed,
}

/**
 * Registers the device after a browser sign-in
 * (`POST /jsonapi.php/v1/app-connect/devices`), so it appears in the
 * person's device list and can be removed there.
 */
fun interface DeviceRegistrar {
    suspend fun register(organization: Organization): RegistrationOutcome
}
