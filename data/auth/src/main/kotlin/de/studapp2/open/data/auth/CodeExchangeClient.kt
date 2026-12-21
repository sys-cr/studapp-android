// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import de.studapp2.open.core.connect.AccessRefusal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Outcome of exchanging the authorization code of a browser sign-in. */
internal sealed interface CodeExchangeResult {
    data class Success(val accessToken: String, val refreshToken: String?, val expiresAtMs: Long?) : CodeExchangeResult

    /** The site refuses the person's app access; another try does not help. */
    data class Refused(val refusal: AccessRefusal) : CodeExchangeResult

    /** Any other refusal or unreadable answer; [error] is the OAuth error code, if it named one. */
    data class Rejected(val error: String?) : CodeExchangeResult
}

/**
 * Exchanges the authorization code at the token endpoint. Not through AppAuth:
 * it keeps only the standard members of an OAuth error and drops the plugin's
 * `app_connect_code`, which tells a blocked account from an expired code.
 */
internal class CodeExchangeClient(private val endpoint: TokenEndpoint) {

    /** [fields] are the grant's parameters. Throws [java.io.IOException] when there is no answer. */
    suspend fun exchange(tokenUrl: String, fields: Map<String, String>): CodeExchangeResult =
        withContext(Dispatchers.IO) {
            interpret(endpoint.post(tokenUrl, formBody(fields.toList())), System.currentTimeMillis())
        }

    internal companion object {
        /** Maps the answer (RFC 6749 §§ 5.1, 5.2) to a result. */
        fun interpret(answer: TokenAnswer, nowMs: Long): CodeExchangeResult {
            val document = TokenDocument.parse(answer.body)
            val access = document.text("access_token")
            val refusal = document.accessRefusal
            return when {
                answer.isSuccess && access != null ->
                    CodeExchangeResult.Success(access, document.text("refresh_token"), document.expiresAtMs(nowMs))
                !answer.isSuccess && refusal != null -> CodeExchangeResult.Refused(refusal)
                else -> CodeExchangeResult.Rejected(document.text("error"))
            }
        }
    }
}
