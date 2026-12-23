// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth.attestation

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/**
 * The device key a site knows the app by, one per site, created in the
 * Android Keystore with the site's challenge (Key Attestation). The private
 * key never leaves the Keystore; the site gets its certificate chain once
 * and a signature at every token refresh.
 */
interface DeviceKeyProvider {
    /** Creates the site's key over [challenge] and returns its chain, the key's certificate first (DER). */
    fun createAttested(orgId: String, challenge: ByteArray): List<ByteArray>

    /** Signs [message] with SHA256withECDSA; `null` when the site has no usable key. */
    fun sign(orgId: String, message: ByteArray): ByteArray?

    fun exists(orgId: String): Boolean

    fun delete(orgId: String)
}

/** [DeviceKeyProvider] on the Android Keystore: EC P-256, sign only, StrongBox not required. */
class AndroidDeviceKeyProvider : DeviceKeyProvider {
    private val keyStore: KeyStore by lazy { KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) } }

    override fun createAttested(orgId: String, challenge: ByteArray): List<ByteArray> {
        val alias = alias(orgId)
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
            .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setAttestationChallenge(challenge)
            .build()
        KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEYSTORE).apply {
            initialize(spec)
            generateKeyPair()
        }
        return keyStore.getCertificateChain(alias)?.map { it.encoded }.orEmpty()
    }

    override fun sign(orgId: String, message: ByteArray): ByteArray? {
        val key = keyStore.getKey(alias(orgId), null) as? PrivateKey ?: return null
        return Signature.getInstance("SHA256withECDSA").run {
            initSign(key)
            update(message)
            sign()
        }
    }

    override fun exists(orgId: String): Boolean =
        runCatching { keyStore.containsAlias(alias(orgId)) }.getOrDefault(false)

    /** Best effort: a Keystore that cannot be opened holds no key to delete either. */
    override fun delete(orgId: String) {
        runCatching { if (keyStore.containsAlias(alias(orgId))) keyStore.deleteEntry(alias(orgId)) }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val ALIAS_PREFIX = "studapp_attest_"
        private const val HASH_HEX_CHARS = 16

        /** The Keystore alias of a site's key: no site id in the clear. */
        fun alias(orgId: String): String {
            val hash = MessageDigest.getInstance("SHA-256").digest(orgId.toByteArray(Charsets.UTF_8))
            return ALIAS_PREFIX + hash.joinToString("") { "%02x".format(it) }.take(HASH_HEX_CHARS)
        }
    }
}
