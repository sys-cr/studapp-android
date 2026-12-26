// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth.attestation

import android.util.Log
import de.studapp2.open.core.domain.OrganizationAttestation
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.ProviderException
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "DeviceAttestor"

/**
 * Form fields of a proof, in order. [newKey] names the key they attest, if
 * any; it counts only once the token endpoint accepted the request
 * ([DeviceAttestor.keep]).
 */
data class AttestationFields(val fields: List<Pair<String, String>>, val newKey: String?) {
    companion object {
        val NONE = AttestationFields(emptyList(), newKey = null)
    }
}

/** Remembers the name of the key each site knows the app by, together with the site's tokens. */
interface KnownDeviceKeys {
    fun deviceKey(orgId: String): String?

    /** `null` forgets the name. */
    suspend fun saveDeviceKey(orgId: String, alias: String?)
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
 * A site without the block gets nothing. When no attestation can be made, the
 * request goes out without a proof and the site decides. A key that only fails
 * to sign for now stays in use; under `enforce` the refresh then waits.
 *
 * Every attestation makes a key of its own. The key the site knows stays in use
 * until a sign-in with another one is stored, so neither a failed attempt nor
 * two at once can take it away.
 *
 * @param fetchChallenge the request to the site's challenge endpoint; returns the challenge text.
 * @param clockOffsetOf by how many seconds the site's clock is ahead, if known.
 */
class DeviceAttestor(
    private val keys: DeviceKeyProvider,
    private val known: KnownDeviceKeys,
    private val fetchChallenge: suspend (url: String) -> String,
    private val clockOffsetOf: (orgId: String) -> Long? = { null },
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** Keys of requests still under way; a sign-out meanwhile leaves them alone. */
    private val pending: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** The attestation of a pairing or a code exchange. */
    suspend fun attestationFields(orgId: String, attestation: OrganizationAttestation?): AttestationFields {
        attestation ?: return AttestationFields.NONE
        return try {
            val challenge = fetchChallenge(attestation.challengeUrl)
            decode(challenge)?.let { attest(orgId, challenge, it) } ?: AttestationFields.NONE
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            skipped(e)
        } catch (e: GeneralSecurityException) {
            skipped(e)
        } catch (e: ProviderException) {
            skipped(e)
        } catch (e: IllegalStateException) {
            skipped(e)
        }
    }

    /** Null when the Keystore gave no chain; a key that is of no use goes at once. */
    private fun attest(orgId: String, challenge: String, bytes: ByteArray): AttestationFields? {
        val alias = keys.newAlias(orgId)
        pending += alias
        var chain = emptyList<ByteArray>()
        try {
            chain = keys.createAttested(alias, bytes)
        } finally {
            if (chain.isEmpty()) drop(alias)
        }
        if (chain.isEmpty()) return null
        return AttestationFields(
            listOf(
                "attestation_format" to FORMAT,
                "attestation_challenge" to challenge,
                "attestation" to chain.joinToString(".") { encode(it) },
            ),
            newKey = alias,
        )
    }

    /** No proof this time: no challenge, or the Keystore refused. */
    private fun skipped(e: Exception): AttestationFields {
        Log.i(TAG, "attestation skipped: ${e::class.simpleName}")
        return AttestationFields.NONE
    }

    /**
     * The signature of a refresh with the site's key, or under `observe` a new
     * key. Null when the key cannot sign right now but the site insists on the
     * signature: the refresh has to wait, as the site would end the sign-in.
     * The site compares the signed time with its own clock, [clockOffset] seconds ahead.
     */
    suspend fun refreshFields(
        orgId: String,
        clientId: String,
        refreshToken: String,
        attestation: OrganizationAttestation?,
        clockOffset: Long = clockOffset(orgId),
    ): AttestationFields? {
        attestation ?: return AttestationFields.NONE
        val key = known.deviceKey(orgId) ?: return withoutKey(orgId, attestation)
        val time = now() / MILLIS_PER_SECOND + clockOffset
        val signature = try {
            keys.sign(key, message(clientId, refreshToken, time))
        } catch (e: GeneralSecurityException) {
            return unsigned(e, attestation)
        } catch (e: ProviderException) {
            return unsigned(e, attestation)
        } catch (e: IllegalStateException) {
            return unsigned(e, attestation)
        }
        if (signature == null) {
            Log.i(TAG, "device key gone, dropped")
            known.saveDeviceKey(orgId, null)
            keys.delete(key)
            return withoutKey(orgId, attestation)
        }
        return AttestationFields(
            listOf(
                "device_proof_format" to FORMAT,
                "device_proof_time" to time.toString(),
                "device_proof" to encode(signature),
            ),
            newKey = null,
        )
    }

    /** By how many seconds the site's clock is ahead; zero while it is not known. */
    fun clockOffset(orgId: String): Long = clockOffsetOf(orgId) ?: 0

    private suspend fun withoutKey(orgId: String, attestation: OrganizationAttestation): AttestationFields =
        if (attestation.isObserve) attestationFields(orgId, attestation) else AttestationFields.NONE

    /** The key stays; a site that only observes takes the refresh without a proof. */
    private fun unsigned(e: Exception, attestation: OrganizationAttestation): AttestationFields? {
        Log.i(TAG, "device key fails for now: ${e::class.simpleName}")
        return if (attestation.isObserve) AttestationFields.NONE else null
    }

    /**
     * Runs [store], which writes the tokens that came with [key] together with
     * its name: from then on it is the one the site knows, and the one before
     * goes. `null` when they came without a key.
     */
    suspend fun keep(orgId: String, key: String?, store: suspend () -> Unit) {
        val replaced = known.deviceKey(orgId)
        store()
        if (replaced != null && replaced != key) keys.delete(replaced)
    }

    /** The request that carried [fields] is over: a key attested in them goes unless it was kept. */
    fun settle(fields: AttestationFields, orgId: String) {
        val key = fields.newKey ?: return
        if (known.deviceKey(orgId) == key) pending -= key else drop(key)
    }

    /** Forgets the site's keys, at sign-out; also those an app quit half-way left behind. */
    suspend fun forget(orgId: String) {
        if (known.deviceKey(orgId) != null) known.saveDeviceKey(orgId, null)
        keys.aliases(orgId).filterNot { it in pending }.forEach(keys::delete)
    }

    private fun drop(alias: String) {
        keys.delete(alias)
        pending -= alias
    }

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
