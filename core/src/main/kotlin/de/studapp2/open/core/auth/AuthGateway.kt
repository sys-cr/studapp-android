// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.auth

import android.content.Intent
import de.studapp2.open.core.connect.DeviceIdentity
import de.studapp2.open.core.domain.Organization

/**
 * The login side of authentication: starts the OAuth2 + PKCE browser flow for
 * an organisation and completes it from the browser result, or redeems a
 * pairing code. Keeps the OAuth library out of the login feature.
 */
interface AuthGateway {
    /** Intent that opens the authorisation page of [org] in a Custom Tab. */
    fun buildAuthIntent(org: Organization): Intent

    /**
     * Exchanges the code in [resultIntent] for tokens and stores them for [org].
     * Returns the access token.
     *
     * @throws InvalidGrantException when the server rejected the grant.
     * @throws de.studapp2.open.core.connect.AccessRefusedException when the site refuses the person's app access.
     */
    suspend fun completeAuthorization(org: Organization, resultIntent: Intent): String

    /**
     * Redeems a pairing code at [org]'s token endpoint and stores the tokens.
     * Returns the version of the operator notice the person confirmed in
     * Stud.IP when creating the code, or null when the site names none.
     *
     * @throws de.studapp2.open.core.connect.PairingException when the site did not redeem it.
     * @throws de.studapp2.open.core.connect.AccessRefusedException when the site refuses the person's app access.
     */
    suspend fun redeemPairingCode(org: Organization, code: String): String?

    /** This device as [org] knows it; the id is created on first use and kept with the site's tokens. */
    suspend fun deviceIdentity(org: Organization): DeviceIdentity

    /**
     * Drops the tokens of [org], e.g. when the device could not be registered
     * after a sign-in, and revokes them where the site has an endpoint for it.
     */
    suspend fun discardSession(org: Organization)
}

/** The authorisation server rejected the grant (expired or already used code). */
class InvalidGrantException(cause: Throwable? = null) : Exception("Authorization grant rejected", cause)

/**
 * The authorization response named another issuer than the server the request
 * went to (RFC 9207 `iss`). The code is not redeemed: an answer from somewhere
 * else must not turn into a session.
 */
class IssuerMismatchException : Exception("Authorization response names a foreign issuer")
