// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.security.KeyStoreException
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import javax.crypto.AEADBadTagException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** The AES-GCM framing of [KeystoreValueCipher], with a software key in place of the keystore's. */
class KeystoreValueCipherTest {

    /** Hands out [first], or a fresh AES key once that was deleted. */
    private class TestKeys(first: SecretKey? = null) : KeySource {
        var deletions = 0

        /** Thrown by the next calls, one each. */
        val failures = ArrayDeque<Exception>()
        private var current: SecretKey? = first

        override fun getOrCreate(): SecretKey {
            failures.removeFirstOrNull()?.let { throw it }
            return current ?: aesKey().also { current = it }
        }

        override fun reload() = Unit

        override fun delete() {
            deletions++
            current = null
        }
    }

    private val plain = "refresh-token-value".encodeToByteArray()
    private val aad = "studapp_tokens_org\u0000refresh_token".encodeToByteArray()

    @Test
    fun `a sealed value opens with the same key and associated data`() {
        val cipher = KeystoreValueCipher(TestKeys())

        val sealed = cipher.encrypt(plain, aad)

        assertArrayEquals(plain, cipher.decrypt(sealed, aad))
        assertEquals(1 + 12 + plain.size + 16, sealed.size)
        assertFalse(sealed.decodeToString().contains("refresh-token-value"))
    }

    @Test
    fun `every seal uses a fresh IV`() {
        val cipher = KeystoreValueCipher(TestKeys())

        assertFalse(cipher.encrypt(plain, aad).contentEquals(cipher.encrypt(plain, aad)))
    }

    @Test
    fun `other associated data, a changed byte or another key is rejected`() {
        val keys = TestKeys()
        val cipher = KeystoreValueCipher(keys)
        val sealed = cipher.encrypt(plain, aad)

        assertThrows<GeneralSecurityException> { cipher.decrypt(sealed, "other".encodeToByteArray()) }
        val tampered = sealed.copyOf().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }
        assertThrows<GeneralSecurityException> { cipher.decrypt(tampered, aad) }
        assertThrows<GeneralSecurityException> { cipher.decrypt(byteArrayOf(2) + sealed.drop(1), aad) }
        assertThrows<GeneralSecurityException> { cipher.decrypt(ByteArray(5), aad) }
        keys.delete()
        assertThrows<GeneralSecurityException> { cipher.decrypt(sealed, aad) }
    }

    @Test
    fun `a key that no longer encrypts is replaced once`() {
        val keys = TestKeys().apply { failures += UnrecoverableKeyException("invalidated") }
        val cipher = KeystoreValueCipher(keys)

        val sealed = cipher.encrypt(plain, aad)

        assertEquals(1, keys.deletions)
        assertEquals(1, cipher.keyVersion)
        assertArrayEquals(plain, cipher.decrypt(sealed, aad))
    }

    @Test
    fun `a keystore that fails for now is asked once more and keeps its key`() {
        val keys = TestKeys()
        val cipher = KeystoreValueCipher(keys)
        val sealed = cipher.encrypt(plain, aad)

        keys.failures += ProviderException("busy")
        assertArrayEquals(plain, cipher.decrypt(sealed, aad))
        repeat(2) { keys.failures += ProviderException("busy") }
        assertThrows<KeystoreUnavailableException> { cipher.encrypt(plain, aad) }
        repeat(2) { keys.failures += ProviderException("busy") }
        assertThrows<KeystoreUnavailableException> { cipher.decrypt(sealed, aad) }

        assertEquals(0, keys.deletions)
        assertArrayEquals(plain, cipher.decrypt(sealed, aad))
    }

    @Test
    fun `lost content is told from a keystore that fails for now`() {
        fun keystore(code: Int) = mockk<KeyStoreException> { every { numericErrorCode } returns code }
        val busy = keystore(KeyStoreException.ERROR_KEYSTORE_FAILURE)
        val lost = listOf(
            AEADBadTagException().apply { initCause(busy) },
            UnrecoverableKeyException("invalidated"),
            InvalidKeyException("no key of that name"),
            ProviderException(keystore(KeyStoreException.ERROR_KEY_CORRUPTED)),
            GeneralSecurityException("not a sealed value"),
            IllegalArgumentException("not Base64"),
        )
        val passing = listOf(
            ProviderException("busy"),
            ProviderException(busy),
            InvalidKeyException("x", busy),
            UnrecoverableKeyException().apply { initCause(busy) },
            java.security.KeyStoreException("system error"),
            IllegalStateException("binder"),
        )

        lost.forEach { assertTrue(it.meansContentLost(), "$it") }
        passing.forEach { assertFalse(it.meansContentLost(), "$it") }
    }

    private companion object {
        fun aesKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    }
}
