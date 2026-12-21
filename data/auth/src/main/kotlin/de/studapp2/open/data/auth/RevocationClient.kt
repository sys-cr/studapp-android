// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * RFC 7009 token revocation: tells the site that a refresh token is no longer
 * wanted, so it stops working there and not only on this device. Transport:
 * [TokenEndpoint].
 */
internal class RevocationClient(private val endpoint: TokenEndpoint) {

    /** True for a `2xx`; RFC 7009 answers `200` for an unknown token as well. */
    suspend fun revoke(url: String, clientId: String, token: String): Boolean = withContext(Dispatchers.IO) {
        try {
            endpoint.post(url, form(clientId, token)).isSuccess
        } catch (_: IOException) {
            false
        }
    }

    internal companion object {
        /** The form body: a public client names itself, the token and its kind. */
        fun form(clientId: String, token: String): String =
            formBody(listOf("client_id" to clientId, "token" to token, "token_type_hint" to "refresh_token"))
    }
}
