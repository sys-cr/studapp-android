// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth.attestation

import android.util.Log
import de.studapp2.open.core.domain.OrganizationAttestation
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.ProviderException
import java.util.Base64

private const val TAG = "DeviceAttestor"

/**
 * Form fields of a proof, in order. [attested] says whether they carry a new
 * key; when the token endpoint does not accept the request, that key goes.
 */
data class AttestationFields(val fields: List<Pair<String, String>>, val attested: Boolean) {
    companion object {
        val NONE = AttestationFields(emptyList(), attested = false)
    }
}

/**
 * The proof that the app is the genuine Stud.App, for a site that asks for
 * it (discovery `attestation`, app-connect contract `attestation.md`):
 *
 * - connecting: a new Keystore key, attested over a one-time challenge of
 *   the site: `attestation_*` fields;
 * - refresh: a signature with that key over the refresh message:
 *   `device_proof_*` fields; a site in `observe` mode that has no key of the
 *   device yet gets an attestation instead.
 *
 * A site without the block gets nothing. When the Keystore fails, the request
 * goes out without a proof and the site decides.
 *
 * @param fetchChallenge the request to the site's challenge endpoint; returns the challenge text.
 */
class DeviceAttestor(
    private val keys: DeviceKeyProvider,
    private val fetchChallenge: suspend (url: String) -> String,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** The attestation of a pairing or a code exchange. */
    suspend fun attestationFields(orgId: String, attestation: OrganizationAttestation?): AttestationFields {
        attestation ?: return AttestationFields.NONE
        return try {
            attest(orgId, attestation)
        } catch (e: IOException) {
            skipped(orgId, e)
        } catch (e: GeneralSecurityException) {
            skipped(orgId, e)
        } catch (e: ProviderException) {
            skipped(orgId, e)
        } catch (e: IllegalStateException) {
            skipped(orgId, e)
        }
    }

    private suspend fun attest(orgId: String, attestation: OrganizationAttestation): AttestationFields {
        val challenge = fetchChallenge(attestation.challengeUrl)
        val bytes = decode(challenge) ?: return AttestationFields.NONE
        val chain = keys.createAttested(orgId, bytes)
        if (chain.isEmpty()) return AttestationFields.NONE
        return AttestationFields(
            listOf(
                "attestation_format" to FORMAT,
                "attestation_challenge" to challenge,
                "attestation" to chain.joinToString(".") { encode(it) },
            ),
            attested = true,
        )
    }

    /** No proof this time: no challenge, or the Keystore refused; a half-made key goes. */
    private fun skipped(orgId: String, e: Exception): AttestationFields {
        Log.i(TAG, "attestation skipped: ${e::class.simpleName}")
        keys.delete(orgId)
        return AttestationFields.NONE
    }

    /** The signature of a refresh with the site's key, or under `observe` a new key. */
    suspend fun refreshFields(
        orgId: String,
        clientId: String,
        refreshToken: String,
        attestation: OrganizationAttestation?,
    ): AttestationFields {
        attestation ?: return AttestationFields.NONE
        if (keys.exists(orgId)) {
            val time = now() / MILLIS_PER_SECOND
            val signature = runCatching { keys.sign(orgId, message(clientId, refreshToken, time)) }.getOrNull()
            if (signature != null) {
                return AttestationFields(
                    listOf(
                        "device_proof_format" to FORMAT,
                        "device_proof_time" to time.toString(),
                        "device_proof" to encode(signature),
                    ),
                    attested = false,
                )
            }
            Log.i(TAG, "device key unusable, dropped")
            keys.delete(orgId)
        }
        return if (attestation.isObserve) attestationFields(orgId, attestation) else AttestationFields.NONE
    }

    /** The token endpoint did not accept the request that carried [fields]: a key attested in them goes. */
    fun rejected(fields: AttestationFields, orgId: String) {
        if (fields.attested) keys.delete(orgId)
    }

    /** Forgets the site's key, at sign-out. */
    fun forget(orgId: String) = keys.delete(orgId)

    companion object {
        const val FORMAT = "android-key"
        const val VERSION_LINE = "app-connect-refresh-v1"
        private const val MILLIS_PER_SECOND = 1_000L

        /** The signed message of a refresh: four lines, each ended by `\n`. */
        fun message(clientId: String, refreshToken: String, time: Long): ByteArray {
            val tokenHash = MessageDigest.getInstance("SHA-256")
                .digest(refreshToken.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            return "$VERSION_LINE\n$clientId\n$tokenHash\n$time\n".toByteArray(Charsets.UTF_8)
        }

        /** Base64url without padding. */
        fun encode(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

        fun decode(text: String): ByteArray? = runCatching { Base64.getUrlDecoder().decode(text) }.getOrNull()
    }
}
