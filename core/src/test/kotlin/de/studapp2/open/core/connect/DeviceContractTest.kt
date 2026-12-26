// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.connect

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DeviceContractTest {

    @Test
    fun `the app introduces itself as an android device`() {
        val device = DeviceIdentity(deviceId = "0f8b2c1e-2a3b-4c5d-8e9f-0a1b2c3d4e5f", name = "Pixel 8")
        assertEquals("android", device.platform)
        assertEquals(DeviceIdentity.PLATFORM, device.platform)
    }

    @Test
    fun `a pairing failure names the reason only`() {
        for (failure in PairingFailure.entries) {
            val exception = PairingException(failure)
            assertEquals(failure, exception.failure)
            assertTrue(exception.message.orEmpty().contains(failure.name))
        }
        assertEquals(6, RegistrationOutcome.entries.size)
    }

    @Test
    fun `an access refusal is read from the plugin's code, anything else is none`() {
        for (refusal in listOf(AccessRefusal.BLOCKED, AccessRefusal.PRIVILEGED)) {
            assertEquals(refusal, AccessRefusal.fromCode(refusal.code))
            assertNull(AccessRefusal.fromTokenError(refusal.code))
        }
        for (refusal in AccessRefusal.entries) {
            assertTrue(AccessRefusedException(refusal).message.orEmpty().contains(refusal.name))
        }
        for (other in listOf(null, "", "app-connect-wrong-client", "APP-CONNECT-ACCESS-BLOCKED")) {
            assertNull(AccessRefusal.fromCode(other))
        }
    }

    @Test
    fun `a refused app check is read from the OAuth error of a token answer`() {
        val required = AccessRefusal.fromTokenError("app_connect_attestation_required")
        assertEquals(AccessRefusal.ATTESTATION_REQUIRED, required)
        assertEquals(AccessRefusal.ATTESTATION_INVALID, AccessRefusal.fromTokenError("app_connect_attestation_invalid"))
        assertNull(AccessRefusal.fromCode("app_connect_attestation_required"))
        assertNull(AccessRefusal.fromTokenError("invalid_grant"))
    }

    @Test
    fun `discovery is asked without an entity tag unless one is known`() = runTest {
        val tags = mutableListOf<String?>()
        val discovery = object : InstanceDiscovery {
            override suspend fun discover(request: ConnectRequest, knownEtag: String?): DiscoveryOutcome {
                tags += knownEtag
                return if (knownEtag == null) DiscoveryOutcome.NotEnabled else DiscoveryOutcome.NotModified
            }
        }
        assertEquals(DiscoveryOutcome.NotEnabled, discovery.discover(ConnectRequest("studip.example.org")))
        assertEquals(DiscoveryOutcome.NotModified, discovery.discover(ConnectRequest("studip.example.org"), "\"e\""))
        assertEquals(listOf(null, "\"e\""), tags)
        assertFalse(DiscoveryOutcome.Invalid("x") == DiscoveryOutcome.Invalid("y"))
        assertEquals(DiscoveryOutcome.Failed(500), DiscoveryOutcome.Failed(500))
    }
}
