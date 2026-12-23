// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import de.studapp2.open.core.connect.AccessRefusal
import de.studapp2.open.core.connect.DeviceIdentity
import de.studapp2.open.core.connect.PairingFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Outcome of a pairing grant. */
internal sealed interface PairingResult {
    /** [confirmedNotice] is the version of the operator notice the person confirmed with the code, if any. */
    data class Success(
        val accessToken: String,
        val refreshToken: String?,
        val expiresAtMs: Long?,
        val confirmedNotice: String? = null,
    ) : PairingResult

    data class Failure(val failure: PairingFailure) : PairingResult

    /** The site refuses the person's app access; another code does not help. */
    data class Refused(val refusal: AccessRefusal) : PairingResult
}

/**
 * Redeems a pairing code at the token endpoint of the app-connect plugin
 * (`grant_type=urn:studip:app-connect:pairing`, RFC 6749 § 4.5 extension
 * grant). Transport: [TokenEndpoint]. The code goes into the request body
 * only; nothing of it is logged.
 */
internal class PairingClient(private val endpoint: TokenEndpoint) {

    suspend fun redeem(
        tokenUrl: String,
        clientId: String,
        code: String,
        device: DeviceIdentity,
        extra: List<Pair<String, String>> = emptyList(),
    ): PairingResult = withContext(Dispatchers.IO) {
        try {
            val answer = endpoint.post(tokenUrl, form(clientId, code, device, extra))
            interpret(answer.status, answer.body, System.currentTimeMillis())
        } catch (_: IOException) {
            PairingResult.Failure(PairingFailure.Unreachable)
        }
    }

    internal companion object {
        const val GRANT_TYPE = "urn:studip:app-connect:pairing"
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val CONFIRMED_NOTICE = "app_connect_disclaimer"
        private const val MAX_NOTICE_VERSION = 64

        /** RFC 6749 § 5.2 error codes the plugin answers with. */
        private val ERRORS = mapOf(
            "slow_down" to PairingFailure.SlowDown,
            "invalid_grant" to PairingFailure.CodeRejected,
            "unsupported_grant_type" to PairingFailure.PairingOff,
            "invalid_client" to PairingFailure.ClientRejected,
        )

        /** The grant's fields; [extra] are those of the app's attestation, when the site asks for one. */
        fun form(
            clientId: String,
            code: String,
            device: DeviceIdentity,
            extra: List<Pair<String, String>> = emptyList(),
        ): String = formBody(
            listOf(
                "grant_type" to GRANT_TYPE,
                "client_id" to clientId,
                "code" to code,
                "device_id" to device.deviceId,
                "device_name" to device.name,
                "platform" to device.platform,
            ) + extra,
        )

        /** Maps the token endpoint's answer (RFC 6749 §§ 5.1, 5.2) to a result. */
        fun interpret(status: Int, body: String, nowMs: Long): PairingResult {
            val document = TokenDocument.parse(body)
            if (status in 200..299) {
                val access = document.text("access_token") ?: return PairingResult.Failure(PairingFailure.Failed)
                return PairingResult.Success(
                    accessToken = access,
                    refreshToken = document.text("refresh_token"),
                    expiresAtMs = document.expiresAtMs(nowMs),
                    confirmedNotice = document.text(CONFIRMED_NOTICE)?.takeIf { it.length <= MAX_NOTICE_VERSION },
                )
            }
            document.accessRefusal?.let { return PairingResult.Refused(it) }
            val failure =
                if (status == HTTP_TOO_MANY_REQUESTS) PairingFailure.SlowDown else ERRORS[document.text("error")]
            return PairingResult.Failure(failure ?: PairingFailure.Failed)
        }
    }
}
