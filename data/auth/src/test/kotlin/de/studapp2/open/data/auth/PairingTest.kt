// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.content.Context
import android.util.Log
import de.studapp2.open.core.connect.AccessRefusal
import de.studapp2.open.core.connect.AccessRefusedException
import de.studapp2.open.core.connect.DeviceIdentity
import de.studapp2.open.core.connect.PairingException
import de.studapp2.open.core.connect.PairingFailure
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.domain.OrganizationAttestation
import de.studapp2.open.data.auth.attestation.DeviceAttestor
import de.studapp2.open.data.auth.attestation.FakeDeviceKeyProvider
import de.studapp2.open.data.auth.attestation.InMemoryKnownDeviceKeys
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.net.URLDecoder

class PairingTest {

    private val device = DeviceIdentity(deviceId = "0f8b2c1e-2a3b-4c5d-8e9f-0a1b2c3d4e5f", name = "Pixel 8")

    @Test
    fun `the grant carries client, code and the device`() {
        val form = PairingClient.form("7", CODE, device)
        val fields = form.split('&').associate { pair ->
            pair.substringBefore('=') to URLDecoder.decode(pair.substringAfter('='), "UTF-8")
        }
        assertEquals(
            mapOf(
                "grant_type" to "urn:studip:app-connect:pairing",
                "client_id" to "7",
                "code" to CODE,
                "device_id" to device.deviceId,
                "device_name" to "Pixel 8",
                "platform" to "android",
            ),
            fields,
        )
    }

    @Test
    fun `the app's attestation follows the device fields`() {
        val extra = listOf("attestation_format" to "android-key", "attestation" to "a.b")
        val form = PairingClient.form("7", CODE, device, extra)
        assertTrue(form.endsWith("&attestation_format=android-key&attestation=a.b"))
    }

    @Test
    fun `a refused app check names its reason`() {
        val required = PairingClient.interpret(400, """{"error":"app_connect_attestation_required"}""", nowMs = 0)
        assertEquals(PairingResult.Refused(AccessRefusal.ATTESTATION_REQUIRED), required)
        val invalid = PairingClient.interpret(400, """{"error":"app_connect_attestation_invalid"}""", nowMs = 0)
        assertEquals(PairingResult.Refused(AccessRefusal.ATTESTATION_INVALID), invalid)
    }

    @Test
    fun `a token response is read, errors are told apart`() {
        val ok = PairingClient.interpret(
            200,
            """{"token_type":"Bearer","expires_in":3600,"access_token":"a","refresh_token":"r"}""",
            nowMs = 1_000,
        )
        assertEquals(PairingResult.Success("a", "r", 3_601_000), ok)
        assertEquals(failure(PairingFailure.CodeRejected), PairingClient.interpret(400, error("invalid_grant"), 0))
        val off = PairingClient.interpret(400, error("unsupported_grant_type"), 0)
        assertEquals(failure(PairingFailure.PairingOff), off)
        assertEquals(failure(PairingFailure.ClientRejected), PairingClient.interpret(401, error("invalid_client"), 0))
        assertEquals(failure(PairingFailure.SlowDown), PairingClient.interpret(429, error("slow_down"), 0))
        assertEquals(failure(PairingFailure.SlowDown), PairingClient.interpret(429, "", 0))
        assertEquals(failure(PairingFailure.Failed), PairingClient.interpret(500, "<html>", 0))
        assertEquals(failure(PairingFailure.Failed), PairingClient.interpret(404, "", 0))
        assertEquals(failure(PairingFailure.Failed), PairingClient.interpret(200, """{"token_type":"Bearer"}""", 0))
    }

    @Test
    fun `the confirmed notice is read, anything but a short string counts as none`() {
        fun notice(value: String) = PairingClient.interpret(
            200,
            """{"access_token":"a","app_connect_disclaimer":$value}""",
            0,
        )
        fun success(version: String?) = PairingResult.Success("a", null, null, confirmedNotice = version)
        assertEquals(success("3f2a9c1b7d40"), notice("\"3f2a9c1b7d40\""))
        assertEquals(success("x".repeat(64)), notice("\"${"x".repeat(64)}\""))
        for (invalid in listOf("\"\"", "\"${"x".repeat(65)}\"", "7", "null", "true", "[\"v1\"]", "{}")) {
            assertEquals(success(null), notice(invalid), invalid)
        }
    }

    @Test
    fun `a refusal about the person's access is told from a spent code`() {
        fun refused(code: String) = PairingClient.interpret(
            400,
            """{"error":"invalid_grant","error_description":"x","app_connect_code":"$code"}""",
            0,
        )
        assertEquals(PairingResult.Refused(AccessRefusal.BLOCKED), refused("app-connect-access-blocked"))
        assertEquals(PairingResult.Refused(AccessRefusal.PRIVILEGED), refused("app-connect-access-privileged"))
        assertEquals(failure(PairingFailure.CodeRejected), refused("app-connect-something-new"))
    }

    @Test
    fun `a refused account stores nothing and names the refusal`() = runTest {
        mockkStatic(Log::class)
        every { Log.w(any<String>(), any<String>()) } returns 0
        val storage = mockk<TokenStorage>(relaxed = true)
        val service = AuthService(
            context = mockk<Context>(relaxed = true),
            tokenStorage = storage,
            refreshCall = { _, _, _, _ -> RefreshResult.Transient },
            pairingCall = { _, _, _, _, _ -> PairingResult.Refused(AccessRefusal.BLOCKED) },
            deviceName = { "Pixel 8" },
        )

        val thrown = assertThrows<AccessRefusedException> { service.redeemPairingCode(ORG, CODE) }

        assertEquals(AccessRefusal.BLOCKED, thrown.refusal)
        coVerify(exactly = 0) { storage.saveSignIn(any(), any()) }
        unmockkStatic(Log::class)
    }

    @Test
    fun `model names are cleaned for the device list`() {
        assertEquals("Pixel 8", DeviceName.sanitize(" Pixel\n 8\u0000 "))
        assertEquals("Android", DeviceName.sanitize(null))
        assertEquals("Android", DeviceName.sanitize("\t"))
        assertEquals(DeviceName.MAX_LENGTH, DeviceName.sanitize("x".repeat(100)).length)
    }

    @Test
    fun `a redeemed code stores the tokens and the site's token endpoint`() = runTest {
        val storage = mockk<TokenStorage>(relaxed = true)
        coEvery { storage.deviceId(ORG.id) } returns device.deviceId
        val calls = mutableListOf<List<Any>>()
        val service = AuthService(
            context = mockk<Context>(relaxed = true),
            tokenStorage = storage,
            refreshCall = { _, _, _, _ -> RefreshResult.Transient },
            pairingCall = { url, client, code, identity, _ ->
                calls += listOf(url, client, code, identity)
                PairingResult.Success("a", "r", 42L, confirmedNotice = "v1")
            },
            deviceName = { "Pixel 8" },
        )

        assertEquals("v1", service.redeemPairingCode(ORG, CODE))

        assertEquals(listOf(listOf(ORG.oauth2TokenUrl, "7", CODE, device)), calls)
        coVerify {
            storage.saveSignIn(ORG.id, StoredSignIn("a", "r", 42L, ORG.oauth2TokenUrl, "7", null, deviceKey = null))
        }
    }

    @Test
    fun `a rejected code stores nothing and names the reason`() = runTest {
        mockkStatic(Log::class)
        every { Log.w(any<String>(), any<String>()) } returns 0
        val storage = mockk<TokenStorage>(relaxed = true)
        coEvery { storage.deviceId(any()) } returns device.deviceId
        val service = AuthService(
            context = mockk<Context>(relaxed = true),
            tokenStorage = storage,
            refreshCall = { _, _, _, _ -> RefreshResult.Transient },
            pairingCall = { _, _, _, _, _ -> PairingResult.Failure(PairingFailure.CodeRejected) },
            deviceName = { "Pixel 8" },
        )

        val thrown = assertThrows<PairingException> { service.redeemPairingCode(ORG, CODE) }

        assertEquals(PairingFailure.CodeRejected, thrown.failure)
        assertFalse(thrown.message.orEmpty().contains(CODE))
        coVerify(exactly = 0) { storage.saveSignIn(any(), any()) }
        assertTrue(service.deviceIdentity(ORG).deviceId == device.deviceId)
        unmockkStatic(Log::class)
    }

    /** A pairing given up on, whose refusal arrives after a second one connected the site. */
    @Test
    fun `an older pairing refused late does not take the key of the newer one`() = runTest {
        mockkStatic(Log::class)
        every { Log.w(any<String>(), any<String>()) } returns 0
        val keys = FakeDeviceKeyProvider()
        val known = InMemoryKnownDeviceKeys()
        val storage = mockk<TokenStorage>(relaxed = true)
        coEvery { storage.saveSignIn(any(), any()) } coAnswers {
            known.saveDeviceKey(firstArg(), secondArg<StoredSignIn>().deviceKey)
        }
        val lateAnswer = CompletableDeferred<PairingResult>()
        val answers = ArrayDeque<suspend () -> PairingResult>()
        answers += { lateAnswer.await() }
        answers += { PairingResult.Success("a", "r", null) }
        val service = AuthService(
            context = mockk<Context>(relaxed = true),
            tokenStorage = storage,
            refreshCall = { _, _, _, _ -> RefreshResult.Transient },
            pairingCall = { _, _, _, _, _ -> answers.removeFirst()() },
            deviceName = { "Pixel 8" },
            attestor = DeviceAttestor(keys, known, { "q2xsZW5nZQ" }),
        )
        val site = ORG.copy(
            attestation = OrganizationAttestation(OrganizationAttestation.ENFORCE, "https://studip.example.org/c"),
        )

        val older = launch { runCatching { service.redeemPairingCode(site, CODE) } }
        runCurrent()
        service.redeemPairingCode(site, CODE)
        lateAnswer.complete(PairingResult.Failure(PairingFailure.CodeRejected))
        older.join()

        assertEquals(1, keys.aliases(site.id).size)
        assertEquals(keys.aliases(site.id).single(), known.deviceKey(site.id))
        unmockkStatic(Log::class)
    }

    private fun error(code: String) = """{"error":"$code","error_description":"x"}"""

    private fun failure(reason: PairingFailure) = PairingResult.Failure(reason)

    private companion object {
        const val CODE = "7K2M9QX4T8WZ3RBN6FJ5HCDV0A"
        val ORG = Organization(
            id = "studip.example.org",
            displayName = "Universität Musterstadt",
            shortTitle = "UMS",
            host = "studip.example.org",
            jsonApiBaseUrl = "https://studip.example.org/jsonapi.php/v1",
            oauth2AuthorizeUrl = "https://studip.example.org/dispatch.php/api/oauth2/authorize",
            oauth2TokenUrl = "https://studip.example.org/jsonapi.php/v1/app-connect/token",
            oauth2ClientId = "7",
            oauth2RedirectUri = "de.studapp2.open:/oauth2/callback",
            iconUrl = null,
            webHomeUrl = null,
        )
    }
}
