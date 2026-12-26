// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import android.util.Log
import de.studapp2.open.core.connect.AccessRefusal
import de.studapp2.open.core.connect.DeviceIdentity
import de.studapp2.open.core.connect.RegistrationOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.IOException

/**
 * Registers the device after a browser sign-in:
 * `POST /jsonapi.php/v1/app-connect/devices` with the calling token, JSON:API
 * type `app-connect-devices`. The plugin binds the token's lineage to a new
 * device of the signed-in person, so it can be listed and removed.
 *
 * `201` and `409` (this sign-in is bound already) both mean done. Network
 * errors and server errors are retried with a growing pause; any other
 * answer (`401`, `403`, `404`, `422`) is final.
 */
class DeviceRegistrationClient(
    private val client: JsonApiClient,
    private val attempts: Int = ATTEMPTS,
    private val pause: suspend (Long) -> Unit = { delay(it) },
    private val log: (String) -> Unit = { Log.w(TAG, it) },
) {
    suspend fun register(device: DeviceIdentity): RegistrationOutcome =
        // A try that is followed by another is not reported, the last one is.
        holdingProblemNotices(failed = { it == RegistrationOutcome.Failed }) { registerWithRetries(device) }

    private suspend fun registerWithRetries(device: DeviceIdentity): RegistrationOutcome {
        val payload = buildJsonObject {
            putJsonObject("data") {
                put("type", TYPE)
                putJsonObject("attributes") {
                    put("device-id", device.deviceId)
                    put("device-name", device.name)
                    put("platform", device.platform)
                }
            }
        }.toString()
        var wait = FIRST_PAUSE_MS
        repeat(attempts) { attempt ->
            val outcome = attempt(payload)
            if (outcome != null) return outcome
            if (attempt < attempts - 1) {
                pause(wait)
                wait *= 2
            }
        }
        return RegistrationOutcome.Failed
    }

    /** One try: an outcome, or null when it is worth another. */
    private suspend fun attempt(payload: String): RegistrationOutcome? = try {
        client.postJson(PATH, payload)
        RegistrationOutcome.Registered
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (rejected: JsonApiException) {
        log("device registration answered ${rejected.httpStatus}")
        outcomeOf(rejected.httpStatus, AppConnectErrors.code(rejected))
    } catch (unreachable: IOException) {
        log("device registration unreachable: ${unreachable::class.simpleName}")
        null
    }

    private fun outcomeOf(status: Int, code: String?): RegistrationOutcome? = when {
        status == HTTP_FORBIDDEN -> refusal(code)
        status == HTTP_CONFLICT -> RegistrationOutcome.AlreadyRegistered
        status >= HTTP_SERVER_ERROR -> null
        else -> RegistrationOutcome.Failed
    }

    private fun refusal(code: String?): RegistrationOutcome = when (code) {
        AccessRefusal.BLOCKED.code -> RegistrationOutcome.AccessBlocked
        AccessRefusal.PRIVILEGED.code -> RegistrationOutcome.AccessPrivileged
        AppConnectErrors.ATTESTATION_REQUIRED -> RegistrationOutcome.AttestationRequired
        else -> RegistrationOutcome.Failed
    }

    companion object {
        const val PATH = "/app-connect/devices"
        const val TYPE = "app-connect-devices"
        private const val TAG = "DeviceRegistration"
        private const val ATTEMPTS = 4
        private const val FIRST_PAUSE_MS = 1_000L
        private const val HTTP_FORBIDDEN = 403
        private const val HTTP_CONFLICT = 409
        private const val HTTP_SERVER_ERROR = 500
    }
}
