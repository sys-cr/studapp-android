// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth.attestation

import android.util.Log
import de.studapp2.open.core.domain.OrganizationAttestation
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/** The app's proof for sites with the app check (app-connect contract `attestation.md`). */
class DeviceAttestorTest {
    private val observe = OrganizationAttestation(OrganizationAttestation.OBSERVE, CHALLENGE_URL)
    private val enforce = OrganizationAttestation(OrganizationAttestation.ENFORCE, CHALLENGE_URL)
    private val keys = FakeDeviceKeyProvider()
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
        DeviceAttestor(keys, fetch, now = { 1_766_491_200_123L })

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

        assertTrue(fields.attested)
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
        assertFalse(keys.exists(ORG))
    }

    @Test
    fun `a refresh is signed with the site's key`() = runTest {
        attestor().attestationFields(ORG, enforce)

        val fields = attestor().refreshFields(ORG, "7", "rt", enforce)

        assertFalse(fields.attested)
        assertEquals(listOf("device_proof_format", "device_proof_time", "device_proof"), fields.fields.map { it.first })
        assertEquals("1766491200", fields.fields[1].second)
        val signature = DeviceAttestor.decode(fields.fields[2].second)
        val verifier = Signature.getInstance("SHA256withECDSA")
        verifier.initVerify(keys.publicKey())
        verifier.update(DeviceAttestor.message("7", "rt", 1_766_491_200))
        assertTrue(verifier.verify(signature))
    }

    @Test
    fun `without a key a refresh attests under observe only`() = runTest {
        assertTrue(attestor().refreshFields(ORG, "7", "rt", observe).attested)
        keys.delete(ORG)
        assertEquals(AttestationFields.NONE, attestor().refreshFields(ORG, "7", "rt", enforce))
    }

    @Test
    fun `a refused attestation drops its key, an accepted one stays`() = runTest {
        val attestor = attestor()
        val fields = attestor.attestationFields(ORG, observe)
        attestor.rejected(AttestationFields(fields.fields, attested = false), ORG)
        assertTrue(keys.exists(ORG))
        attestor.rejected(fields, ORG)
        assertFalse(keys.exists(ORG))
    }

    @Test
    fun `the keystore alias names no site`() {
        val alias = AndroidDeviceKeyProvider.alias("studip.example.org")
        assertTrue(alias.startsWith("studapp_attest_"))
        assertFalse(alias.contains("studip"))
        assertEquals(alias, AndroidDeviceKeyProvider.alias("studip.example.org"))
    }

    /** A key provider with a software EC key and a made-up chain. */
    private class FakeDeviceKeyProvider : DeviceKeyProvider {
        val chain = listOf(byteArrayOf(1, 2, 3), byteArrayOf(4, 5))
        val challenges = mutableListOf<ByteArray>()
        var failCreate = false
        private val keys = mutableMapOf<String, java.security.KeyPair>()

        fun publicKey() = keys.getValue(ORG).public

        override fun createAttested(orgId: String, challenge: ByteArray): List<ByteArray> {
            check(!failCreate) { "keystore unavailable" }
            challenges += challenge
            keys[orgId] = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }
                .generateKeyPair()
            return chain
        }

        override fun sign(orgId: String, message: ByteArray): ByteArray? {
            val key: PrivateKey = keys[orgId]?.private ?: return null
            return Signature.getInstance("SHA256withECDSA").run {
                initSign(key)
                update(message)
                sign()
            }
        }

        override fun exists(orgId: String) = orgId in keys

        override fun delete(orgId: String) {
            keys.remove(orgId)
        }
    }

    private companion object {
        const val ORG = "studip.example.org"
        const val CHALLENGE = "q2xsZW5nZS1vZi10aGlydHktdHdvLWJ5dGVzLWhlcmU"
        const val CHALLENGE_URL = "https://studip.example.org/jsonapi.php/v1/app-connect/attestation/challenge"
        const val VECTOR_SHA256 = "2d361d66d4bd8d52f553481e3e15ae7e6663604c0ae01d2b1108a8ac12788184"
    }
}
