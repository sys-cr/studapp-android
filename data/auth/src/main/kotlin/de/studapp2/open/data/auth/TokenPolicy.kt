// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

/** Tokens are treated as expired this long before their advertised expiry. */
internal const val TOKEN_EXPIRY_SKEW_MS = 60_000L

// AppAuth error types and codes, kept as plain ints so the decisions stay testable.
internal const val OAUTH_TYPE_GENERAL_ERROR = 0
internal const val OAUTH_TYPE_TOKEN_ERROR = 2
internal const val OAUTH_CODE_INVALID_GRANT = 2002

/**
 * True when a stored access token may still be sent. An unknown expiry counts
 * as valid; a known one must lie more than [TOKEN_EXPIRY_SKEW_MS] in the future.
 */
internal fun isAccessTokenUsable(hasAccessToken: Boolean, expiresAtMs: Long?, nowMs: Long): Boolean {
    if (!hasAccessToken) return false
    return expiresAtMs == null || nowMs < expiresAtMs - TOKEN_EXPIRY_SKEW_MS
}

/** True for an OAuth invalid_grant token error. */
internal fun isInvalidGrant(type: Int, code: Int): Boolean = type == OAUTH_TYPE_TOKEN_ERROR &&
    code == OAUTH_CODE_INVALID_GRANT

/** Description of league/oauth2-server's invalidRefreshToken and invalidGrant errors. */
private const val INVALID_REFRESH_TOKEN = "refresh token is invalid"

/**
 * Markers of league/oauth2-server's grant and client errors. Stud.IP (6.2 and
 * later) does not catch `OAuthServerException` at the token endpoint, so the
 * error arrives as its generic HTML 500 page – which still carries the
 * exception message, in production as in development.
 */
internal val DEAD_GRANT_MARKERS = listOf(
    INVALID_REFRESH_TOKEN,
    "Client authentication failed", // invalidClient
    "OAuthServerException", // development page with stack trace
)

/**
 * True when a failed token-endpoint response means the refresh token is dead
 * and the session must end.
 *
 * Only a response that names the OAuth error counts. A bare HTML error page –
 * maintenance, PHP fatal, database outage, reverse proxy – is a server hiccup:
 * ending the session then would sign out every user of the university at once
 * and wipe their offline data. Network errors never reach this check.
 */
internal fun isDeadRefreshResponse(status: Int, body: String): Boolean = when (status) {
    // The plugin's token endpoint reports a removed device as league/oauth2-server
    // does: `invalid_request` with this description.
    400, 401 ->
        "invalid_grant" in body ||
            "invalid_client" in body ||
            body.contains(INVALID_REFRESH_TOKEN, ignoreCase = true)
    500 -> DEAD_GRANT_MARKERS.any { body.contains(it, ignoreCase = true) }
    else -> false
}
