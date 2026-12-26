// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth.attestation

import android.security.KeyStoreException
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.util.Log
import de.studapp2.open.core.domain.OrganizationAttestation
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException
import java.security.InvalidKeyException
import java.security.MessageDigest
import java.security.ProviderException
import java.security.Signature
import java.security.SignatureException
import java.security.UnrecoverableKeyException

/** The app's proof for sites with the app check (app-connect contract `attestation.md`). */
class DeviceAttestorTest {
    private val observe = OrganizationAttestation(OrganizationAttestation.OBSERVE, CHALLENGE_URL)
    private val enforce = OrganizationAttestation(OrganizationAttestation.ENFORCE, CHALLENGE_URL)
    private val keys = FakeDeviceKeyProvider()
    private val known = InMemoryKnownDeviceKeys()
    private val fetched = mutableListOf<String>()

    @BeforeEach
    fun quietLog() {
        mockkStatic(Log::class)
        every { Log.i(any<String>(), any<String>()) } returns 0
    }

    @AfterEach
    fun restoreLog() = unmockkStatic(Log::class)

    private fun attestor(
        fetch: suspend (String) -> String = {
            fetched += it
            CHALLENGE
        },
    ) =
        DeviceAttestor(keys, known, fetch, now = { 1_766_491_200_123L })

    @Test
    fun `the refresh message matches the contract vector`() {
        val message = DeviceAttestor.message("1fd2d9f1-6f53-4d5b-9c27-5e1f2d7a5c10", "def50200a1b2c3", 1_766_491_200)
        val sha = MessageDigest.getInstance("SHA-256").digest(message).joinToString("") { "%02x".format(it) }
        assertEquals(VECTOR_SHA256, sha)
        assertTrue(String(message).startsWith("app-connect-refresh-v1\n1fd2d9f1-6f53-4d5b-9c27-5e1f2d7a5c10\n"))
        assertTrue(String(message).endsWith("\n1766491200\n"))
    }

    @Test
    fun `a site without the block gets nothing`() = runTest {
        assertEquals(AttestationFields.NONE, attestor().attestationFields(ORG, null))
        assertEquals(AttestationFields.NONE, attestor().refreshFields(ORG, "7", "rt", null))
        assertTrue(fetched.isEmpty())
    }

    @Test
    fun `an attestation is a new key over the challenge bytes, the chain joined by dots`() = runTest {
        val fields = attestor().attestationFields(ORG, enforce)

        assertEquals(keys.aliases(ORG).single(), fields.newKey)
        val names = fields.fields.map { it.first }
        assertEquals(listOf("attestation_format", "attestation_challenge", "attestation"), names)
        assertEquals("android-key", fields.fields[0].second)
        assertEquals(CHALLENGE, fields.fields[1].second)
        assertEquals(keys.chain.joinToString(".") { DeviceAttestor.encode(it) }, fields.fields[2].second)
        assertArrayEquals(DeviceAttestor.decode(CHALLENGE), keys.challenges.single())
        assertEquals(listOf(CHALLENGE_URL), fetched)
    }

    @Test
    fun `no challenge or no keystore means no proof, and no key left`() = runTest {
        val unreachable = attestor { throw IOException("offline") }.attestationFields(ORG, enforce)
        assertEquals(AttestationFields.NONE, unreachable)

        keys.failCreate = true
        assertEquals(AttestationFields.NONE, attestor().attestationFields(ORG, enforce))
        assertTrue(keys.aliases(ORG).isEmpty())
    }

    @Test
    fun `a refresh is signed with the site's key`() = runTest {
        val key = connect()

        val fields = checkNotNull(attestor().refreshFields(ORG, "7", "rt", enforce))

        assertNull(fields.newKey)
        assertEquals(listOf("device_proof_format", "device_proof_time", "device_proof"), fields.fields.map { it.first })
        assertEquals("1766491200", fields.fields[1].second)
        val signature = DeviceAttestor.decode(fields.fields[2].second)
        val verifier = Signature.getInstance("SHA256withECDSA")
        verifier.initVerify(keys.publicKey(key))
        verifier.update(DeviceAttestor.message("7", "rt", 1_766_491_200))
        assertTrue(verifier.verify(signature))
    }

    @Test
    fun `without a key a refresh attests under observe only`() = runTest {
        assertNotNull(attestor().refreshFields(ORG, "7", "rt", observe)?.newKey)
        assertEquals(AttestationFields.NONE, attestor().refreshFields(ORG, "7", "rt", enforce))
    }

    @Test
    fun `a key the keystore lost is forgotten`() = runTest {
        val key = connect()
        keys.delete(key)

        assertEquals(AttestationFields.NONE, attestor().refreshFields(ORG, "7", "rt", enforce))
        assertNull(known.deviceKey(ORG))
    }

    @Test
    fun `a key that fails for now stays, and a refresh waits only where the proof is a must`() = runTest {
        val key = connect()
        fetched.clear()
        listOf(InvalidKeyException("busy"), ProviderException("busy"), IllegalStateException("busy")).forEach {
            keys.signFailure = it

            assertNull(attestor().refreshFields(ORG, "7", "rt", enforce))
            assertEquals(AttestationFields.NONE, attestor().refreshFields(ORG, "7", "rt", observe))
        }

        assertEquals(key, known.deviceKey(ORG))
        assertEquals(listOf(key), keys.aliases(ORG))
        assertTrue(fetched.isEmpty(), "no new key while the old one is only busy")
        keys.signFailure = null
        assertEquals("device_proof", attestor().refreshFields(ORG, "7", "rt", enforce)?.fields?.last()?.first)
    }

    @Test
    fun `only a missing, invalidated or corrupted key is gone for good`() {
        fun keystore(code: Int) = mockk<KeyStoreException> { every { numericErrorCode } returns code }
        val gone = listOf(
            KeyPermanentlyInvalidatedException(),
            UnrecoverableKeyException("invalidated"),
            InvalidKeyException("x", keystore(KeyStoreException.ERROR_KEY_DOES_NOT_EXIST)),
            InvalidKeyException("x", keystore(KeyStoreException.ERROR_KEY_CORRUPTED)),
        )
        val passing = listOf(
            InvalidKeyException("x", keystore(KeyStoreException.ERROR_KEYSTORE_FAILURE)),
            InvalidKeyException("x"),
            SignatureException("x"),
            InvalidKeyException("x", IllegalStateException()),
        )

        gone.forEach { assertTrue(it.meansKeyGone(), "$it") }
        passing.forEach { assertFalse(it.meansKeyGone(), "$it") }
    }

    @Test
    fun `an attempt that fails leaves the key in use alone`() = runTest {
        val key = connect()
        val attestor = attestor()

        val refused = attestor.attestationFields(ORG, enforce)
        attestor.settle(refused, ORG)
        attestor { throw IOException("offline") }.attestationFields(ORG, enforce)
        keys.failCreate = true
        attestor.attestationFields(ORG, enforce)

        assertEquals(listOf(key), keys.aliases(ORG))
        assertEquals(key, known.deviceKey(ORG))
    }

    @Test
    fun `an older attempt that fails late leaves the key of the newer one alone`() = runTest {
        val attestor = attestor()
        val older = attestor.attestationFields(ORG, enforce)
        val newer = attestor.attestationFields(ORG, enforce)
        attestor.keep(ORG, newer.newKey) { known.saveDeviceKey(ORG, newer.newKey) }
        attestor.settle(newer, ORG)

        attestor.settle(older, ORG)

        assertEquals(listOf(newer.newKey), keys.aliases(ORG))
        assertEquals(newer.newKey, known.deviceKey(ORG))
    }

    @Test
    fun `a stored sign-in replaces the key before, also when it came without one`() = runTest {
        connect()
        val next = connect()
        assertEquals(listOf(next), keys.aliases(ORG))

        attestor().keep(ORG, null) { known.saveDeviceKey(ORG, null) }

        assertTrue(keys.aliases(ORG).isEmpty())
        assertNull(known.deviceKey(ORG))
    }

    @Test
    fun `a sign-out removes every key but that of a sign-in under way`() = runTest {
        connect()
        keys.createAttested(keys.newAlias(ORG), byteArrayOf(1)) // Left behind by an app that was quit.
        val attestor = attestor()
        val underWay = attestor.attestationFields(ORG, enforce)

        attestor.forget(ORG)

        assertEquals(listOf(underWay.newKey), keys.aliases(ORG))
        assertNull(known.deviceKey(ORG))
    }

    @Test
    fun `the keystore alias names no site and is never used twice`() {
        val provider = AndroidDeviceKeyProvider()
        val alias = provider.newAlias(ORG)
        assertTrue(alias.startsWith(AndroidDeviceKeyProvider.aliasPrefix(ORG)))
        assertTrue(alias.startsWith("studapp_attest_"))
        assertFalse(alias.contains("studip"))
        assertNotEquals(alias, provider.newAlias(ORG))
    }

    /** A finished sign-in; returns the name of its key. */
    private suspend fun connect(): String {
        val attestor = attestor()
        val fields = attestor.attestationFields(ORG, enforce)
        attestor.keep(ORG, fields.newKey) { known.saveDeviceKey(ORG, fields.newKey) }
        attestor.settle(fields, ORG)
        return checkNotNull(fields.newKey)
    }

    private companion object {
        const val ORG = "studip.example.org"
        const val CHALLENGE = "q2xsZW5nZS1vZi10aGlydHktdHdvLWJ5dGVzLWhlcmU"
        const val CHALLENGE_URL = "https://studip.example.org/jsonapi.php/v1/app-connect/attestation/challenge"
        const val VECTOR_SHA256 = "2d361d66d4bd8d52f553481e3e15ae7e6663604c0ae01d2b1108a8ac12788184"
    }
}
