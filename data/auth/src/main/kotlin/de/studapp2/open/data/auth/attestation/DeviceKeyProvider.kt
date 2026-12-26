// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth.attestation

import android.security.KeyStoreException
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.Signature
import java.security.UnrecoverableKeyException
import java.security.spec.ECGenParameterSpec
import java.util.UUID

/**
 * The keys a site can know the app by, created in the Android Keystore with
 * the site's challenge (Key Attestation). The private key never leaves the
 * Keystore; the site gets its certificate chain once and a signature at every
 * token refresh. Every key has a name of its own, so a new one never replaces
 * the key the site still knows; [DeviceAttestor] decides which one counts.
 */
interface DeviceKeyProvider {
    /** A name for a new key of the site. */
    fun newAlias(orgId: String): String

    /** Creates the key [alias] over [challenge] and returns its chain, the key's certificate first (DER). */
    fun createAttested(alias: String, challenge: ByteArray): List<ByteArray>

    /**
     * Signs [message] with SHA256withECDSA; `null` when the key [alias] is gone
     * for good. Throws when the Keystore only fails to use it right now.
     */
    fun sign(alias: String, message: ByteArray): ByteArray?

    /** The names of all keys of the site. */
    fun aliases(orgId: String): List<String>

    fun delete(alias: String)
}

/** [DeviceKeyProvider] on the Android Keystore: EC P-256, sign only, StrongBox not required. */
class AndroidDeviceKeyProvider : DeviceKeyProvider {
    private val keyStore: KeyStore by lazy { KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) } }

    override fun newAlias(orgId: String): String = aliasPrefix(orgId) + "_" + UUID.randomUUID()

    override fun createAttested(alias: String, challenge: ByteArray): List<ByteArray> {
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

    override fun sign(alias: String, message: ByteArray): ByteArray? = try {
        (keyStore.getKey(alias, null) as? PrivateKey)?.let { signed(it, message) }
    } catch (e: GeneralSecurityException) {
        if (e.meansKeyGone()) null else throw e
    }

    private fun signed(key: PrivateKey, message: ByteArray): ByteArray =
        Signature.getInstance("SHA256withECDSA").run {
            initSign(key)
            update(message)
            sign()
        }

    override fun aliases(orgId: String): List<String> = runCatching {
        keyStore.aliases().toList().filter { it.startsWith(aliasPrefix(orgId)) }
    }.getOrDefault(emptyList())

    /** Best effort: a Keystore that cannot be opened holds no key to delete either. */
    override fun delete(alias: String) {
        runCatching { if (keyStore.containsAlias(alias)) keyStore.deleteEntry(alias) }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val ALIAS_PREFIX = "studapp_attest_"
        private const val HASH_HEX_CHARS = 16

        /** What the aliases of a site's keys start with: no site id in the clear. */
        fun aliasPrefix(orgId: String): String {
            val hash = MessageDigest.getInstance("SHA-256").digest(orgId.toByteArray(Charsets.UTF_8))
            return ALIAS_PREFIX + hash.joinToString("") { "%02x".format(it) }.take(HASH_HEX_CHARS)
        }
    }
}

private val GONE_FOR_GOOD = setOf(KeyStoreException.ERROR_KEY_DOES_NOT_EXIST, KeyStoreException.ERROR_KEY_CORRUPTED)

/**
 * Whether no later attempt can use the key either. Loading an invalidated key
 * reports an [UnrecoverableKeyException] without a cause; a failure of the
 * Keystore itself is its cause.
 */
internal fun GeneralSecurityException.meansKeyGone(): Boolean = when (val reason = cause) {
    null -> this is KeyPermanentlyInvalidatedException || this is UnrecoverableKeyException
    is KeyStoreException -> reason.meansKeyGone()
    else -> false
}

internal fun KeyStoreException.meansKeyGone(): Boolean = numericErrorCode in GONE_FOR_GOOD
