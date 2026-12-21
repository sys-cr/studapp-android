// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Where the value key lives; [AndroidKeystoreKey] in the app, a plain key in tests. */
internal interface KeySource {
    fun getOrCreate(): SecretKey

    fun delete()
}

/**
 * AES-256-GCM with a key that never leaves the Android Keystore. Each value
 * gets a fresh IV from the keystore; the output is
 * `version (1 byte) · IV (12 bytes) · ciphertext · tag (16 bytes)`.
 *
 * A key that exists but no longer encrypts (a keystore bug, a vendor
 * lock-screen change) is replaced once. Stores sealed with the old key then
 * fail to open and are recreated empty by [openSecurePreferences] – for tokens
 * that ends the session, which is all that can be done without the key.
 */
internal class KeystoreValueCipher(private val keys: KeySource = AndroidKeystoreKey(KEY_ALIAS)) : ValueCipher {

    override fun encrypt(plain: ByteArray, aad: ByteArray): ByteArray = try {
        encryptWith(keys.getOrCreate(), plain, aad)
    } catch (broken: GeneralSecurityException) {
        replaceKeyAndEncrypt(plain, aad, broken)
    } catch (broken: ProviderException) {
        replaceKeyAndEncrypt(plain, aad, broken)
    }

    override fun decrypt(sealed: ByteArray, aad: ByteArray): ByteArray {
        if (sealed.size < HEADER_SIZE || sealed[0] != FORMAT) throw GeneralSecurityException("not a sealed value")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, keys.getOrCreate(), GCMParameterSpec(TAG_BITS, sealed, 1, IV_SIZE))
        cipher.updateAAD(aad)
        return cipher.doFinal(sealed, HEADER_SIZE, sealed.size - HEADER_SIZE)
    }

    private fun replaceKeyAndEncrypt(plain: ByteArray, aad: ByteArray, cause: Exception): ByteArray {
        keys.delete()
        return try {
            encryptWith(keys.getOrCreate(), plain, aad)
        } catch (again: GeneralSecurityException) {
            throw again.apply { addSuppressed(cause) }
        }
    }

    private fun encryptWith(key: SecretKey, plain: ByteArray, aad: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        // The keystore insists on choosing the IV itself (randomized encryption).
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD(aad)
        val iv = cipher.iv
        check(iv.size == IV_SIZE) { "unexpected IV size ${iv.size}" }
        return byteArrayOf(FORMAT) + iv + cipher.doFinal(plain)
    }

    internal companion object {
        const val KEY_ALIAS = "studapp_prefs_value_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val FORMAT: Byte = 1
        private const val IV_SIZE = 12
        private const val HEADER_SIZE = 1 + IV_SIZE
        private const val TAG_BITS = 128
    }
}

/** A non-exportable AES-256 key in the `AndroidKeyStore`, created on first use. */
internal class AndroidKeystoreKey(private val alias: String) : KeySource {
    @Volatile
    private var cached: SecretKey? = null

    override fun getOrCreate(): SecretKey = cached ?: synchronized(this) {
        cached ?: (keyStore().getKey(alias, null) as SecretKey? ?: generate()).also { cached = it }
    }

    override fun delete() = synchronized(this) {
        cached = null
        runCatching { keyStore().deleteEntry(alias) }
        Unit
    }

    private fun generate(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        .apply {
            init(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(KEY_BITS)
                    .build(),
            )
        }
        .generateKey()

    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }

    private companion object {
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val KEY_BITS = 256
    }
}
