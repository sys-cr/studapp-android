// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.connect

/**
 * The `iss` of an authorization response (RFC 9207): which server says it
 * issued the code the app is about to redeem.
 *
 * Stud.IP does not send the parameter today, and a client that has no issuer
 * metadata may not refuse a response for leaving it out – so an absent `iss`
 * is accepted. When one is there, it has to name the server the authorization
 * request went to: the authorize, token and JSON:API endpoints of a site share
 * one origin (checked when the discovery is read), so an `iss` from anywhere
 * else means the answer did not come from the server the app asked.
 */
object OauthIssuer {
    /**
     * Whether [issuer] names a server other than the one behind
     * [authorizeUrl]. Null or blank is not foreign (see above); anything that
     * is not a usable absolute URL is.
     */
    fun isForeign(issuer: String?, authorizeUrl: String): Boolean {
        val named = issuer?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        val expected = SiteUrls.origin(authorizeUrl) ?: return true
        return SiteUrls.origin(named) != expected
    }
}
