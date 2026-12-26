// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import de.studapp2.open.core.connect.AccessRefusal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Outcome of a refresh-token grant. */
internal sealed interface RefreshResult {
    data class Success(val accessToken: String, val refreshToken: String?, val expiresAtMs: Long?) : RefreshResult

    /**
     * The server rejected the grant for good; [status] is the HTTP status.
     * [refusal] is set when the site refuses the person's app access, `null`
     * when the grant itself is gone (device removed, sign-in revoked or run out).
     * [clockOffset], with a refused proof only: how many seconds the server's
     * clock is ahead of the device's.
     */
    data class Dead(
        val status: Int,
        val refusal: AccessRefusal? = null,
        val clockOffset: Long? = null,
    ) : RefreshResult

    /** No verdict: network error, outage page or an answer we cannot read. */
    data object Transient : RefreshResult
}

/**
 * Performs the refresh-token grant itself instead of through AppAuth.
 *
 * AppAuth reports every non-JSON answer as the same deserialization error and
 * drops status and body. Stud.IP answers a dead refresh token with an HTML 500
 * page – so does a maintenance window. Telling them apart needs the body, see
 * [isDeadRefreshResponse]. Transport: [TokenEndpoint].
 */
internal class RefreshTokenClient(private val endpoint: TokenEndpoint) {

    /** [extra] are the fields of the device's proof, when the site asks for one. */
    suspend fun refresh(
        url: String,
        clientId: String,
        token: String,
        extra: List<Pair<String, String>> = emptyList(),
    ): RefreshResult = withContext(Dispatchers.IO) {
        try {
            val form = formBody(
                listOf("grant_type" to "refresh_token", "refresh_token" to token, "client_id" to clientId) + extra,
            )
            interpret(endpoint.post(url, form), System.currentTimeMillis())
        } catch (_: IOException) {
            RefreshResult.Transient
        }
    }

    internal companion object {
        /** Maps the answer (RFC 6749 §§ 5.1, 5.2) to a result; anything unreadable counts as transient. */
        fun interpret(answer: TokenAnswer, nowMs: Long): RefreshResult {
            val document = TokenDocument.parse(answer.body)
            val refusal = document.accessRefusal.takeIf { answer.status in REFUSAL_STATUSES }
            return when {
                answer.isSuccess -> success(document, nowMs)

                refusal != null || isDeadRefreshResponse(answer.status, answer.body) ->
                    RefreshResult.Dead(
                        answer.status,
                        refusal,
                        answer.serverTimeMs
                            ?.takeIf { refusal == AccessRefusal.ATTESTATION_INVALID }
                            ?.let { (it - nowMs) / MILLIS_PER_SECOND },
                    )
                else -> RefreshResult.Transient
            }
        }

        private fun success(document: TokenDocument, nowMs: Long): RefreshResult {
            val access = document.text("access_token") ?: return RefreshResult.Transient
            return RefreshResult.Success(access, document.text("refresh_token"), document.expiresAtMs(nowMs))
        }

        private const val MILLIS_PER_SECOND = 1_000L
        private val REFUSAL_STATUSES = setOf(400, 401, 403)
    }
}
