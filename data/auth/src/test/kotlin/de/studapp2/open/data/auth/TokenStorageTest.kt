// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.ProviderException

/**
 * [TokenStorage] over the secure store with a fake cipher and in-memory files
 * that mirror a `shared_prefs` directory, so migration and wipe are visible.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TokenStorageTest {
    @TempDir
    lateinit var dataDir: File

    private val files = mutableMapOf<String, InMemoryPreferences>()
    private val legacy = mutableMapOf<String, Map<String, Any>?>()
    private val cipher = FakeCipher()
    private lateinit var context: Context

    private val sharedPrefs get() = File(dataDir, "shared_prefs")

    @BeforeEach
    fun setUp() {
        mockkStatic(Log::class)
        every { Log.w(any<String>(), any<String>()) } returns 0
        val info = mockk<ApplicationInfo>()
        info.dataDir = dataDir.path
        context = mockk {
            every { applicationInfo } returns info
            every { getSharedPreferences(any(), any()) } answers { raw(firstArg()) }
            every { deleteSharedPreferences(any()) } answers {
                files.remove(firstArg<String>())
                File(sharedPrefs, "${firstArg<String>()}.xml").delete()
            }
        }
    }

    @AfterEach
    fun tearDown() = unmockkStatic(Log::class)

    /** A preferences file, also present in `shared_prefs` like the platform keeps it. */
    private fun raw(name: String): InMemoryPreferences = files.getOrPut(name) {
        sharedPrefs.mkdirs()
        File(sharedPrefs, "$name.xml").writeText("")
        InMemoryPreferences()
    }

    private val ops = SecureStoreOps(
        raw = ::raw,
        cipher = cipher,
        readLegacy = { legacy.getValue(it) ?: throw GeneralSecurityException("keyset unreadable") },
        log = {},
    )

    private fun storage() = TokenStorage(context) { name, onReset -> openSecurePreferences(name, onReset, ops) }

    /** Leaves an old-format token file for [org], as an earlier app version did. */
    private fun seedLegacy(org: String, content: Map<String, Any>?) {
        val name = "${TokenStorage.PREFS_PREFIX}$org"
        legacy[name] = content
        raw(name).entries += mapOf(
            LegacyEncryptedPreferences.KEY_KEYSET to "keyset",
            LegacyEncryptedPreferences.VALUE_KEYSET to "keyset",
            "AZ2VuY3J5cHRlZA==" to "AWVuY3J5cHRlZA==",
        )
    }

    @Test
    fun `tokens, config and device id round-trip through a new process`() = runTest {
        val storage = storage()
        storage.saveSignIn(ORG, SIGN_IN)
        val deviceId = storage.deviceId(ORG)

        val next = storage()

        assertEquals("access", next.getAccessToken(ORG))
        assertEquals("refresh", next.getRefreshToken(ORG))
        assertEquals(4_102_444_800_000, next.getAccessExpiry(ORG))
        assertTrue(next.hasValidAccessToken(ORG))
        assertEquals(TOKEN_URL, next.getTokenUrl(ORG))
        assertEquals(CLIENT_ID, next.getClientId(ORG))
        assertEquals(REVOCATION_URL, next.getRevocationUrl(ORG))
        assertEquals("key-1", next.deviceKey(ORG))
        assertEquals(deviceId, next.deviceId(ORG))
    }

    @Test
    fun `a sign-in is one write, so the app cannot be quit half-way through it`() = runTest {
        storage().saveSignIn(ORG, SIGN_IN)

        assertEquals(1, raw(tokenPrefsName(ORG)).commits)
    }

    @Test
    fun `a sign-in the disk does not take fails and leaves nothing behind`() = runTest {
        val storage = storage()
        raw(tokenPrefsName(ORG)).writable = false

        assertThrows<IOException> { storage.saveSignIn(ORG, SIGN_IN) }

        assertNull(storage.getAccessToken(ORG))
        assertNull(storage().getAccessToken(ORG))
    }

    @Test
    fun `refreshed tokens stay in use while the disk does not take them, with their key`() = runTest {
        val storage = storage()
        storage.saveSignIn(ORG, SIGN_IN)
        raw(tokenPrefsName(ORG)).writable = false

        storage.saveTokens(ORG, "access-2", "refresh-2", null, newDeviceKey = "key-2")

        assertEquals("refresh-2", storage.getRefreshToken(ORG))
        assertEquals("key-2", storage.deviceKey(ORG))
    }

    @Test
    fun `tokens the disk does not let go of are deleted with their file`() = runTest {
        val storage = storage()
        storage.saveSignIn(ORG, SIGN_IN)
        raw(tokenPrefsName(ORG)).writable = false

        storage.clearTokens(ORG)

        assertFalse(tokenPrefsName(ORG) in files)
        assertNull(storage.getAccessToken(ORG))
    }

    @Test
    fun `a missing refresh token or expiry is removed, not kept from before`() = runTest {
        val storage = storage()
        storage.saveTokens(ORG, "access", "refresh", 1_000)
        storage.saveTokens(ORG, "access-2", null, null)

        val next = storage()
        assertEquals("access-2", next.getAccessToken(ORG))
        assertNull(next.getRefreshToken(ORG))
        assertNull(next.getAccessExpiry(ORG))
    }

    @Test
    fun `an old token file is migrated with all its keys, the device id included`() = runTest {
        seedLegacy(
            ORG,
            mapOf(
                "access_token" to "old-access",
                "refresh_token" to "old-refresh",
                "access_token_expiry" to 4_102_444_800_000,
                "oauth_token_url" to TOKEN_URL,
                "oauth_client_id" to CLIENT_ID,
                "device_id" to DEVICE_ID,
            ),
        )

        val storage = storage()

        assertEquals("old-access", storage.getAccessToken(ORG))
        assertEquals("old-refresh", storage.getRefreshToken(ORG))
        assertEquals(TOKEN_URL, storage.getTokenUrl(ORG))
        assertEquals(CLIENT_ID, storage.getClientId(ORG))
        assertEquals(DEVICE_ID, storage.deviceId(ORG))
        val raw = files.getValue("${TokenStorage.PREFS_PREFIX}$ORG").entries
        assertFalse(LegacyEncryptedPreferences.isLegacy(raw), "old keysets survived: ${raw.keys}")
        // Once migrated, another process reads the new file without the old format.
        legacy.clear()
        assertEquals(DEVICE_ID, storage().deviceId(ORG))
    }

    @Test
    fun `an old token file the keystore lost ends the session`() = runTest {
        seedLegacy(ORG, content = null)
        val storage = storage()
        val service = AuthService(context, storage) { _, _, _, _ -> RefreshResult.Transient }
        val expired = mutableListOf<String>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            service.sessionExpired.collect { expired += it }
        }

        assertNull(storage.getAccessToken(ORG))

        assertEquals(listOf(ORG), expired)
        assertEquals(emptyMap<String, Any>(), files.getValue("${TokenStorage.PREFS_PREFIX}$ORG").entries)
    }

    @Test
    fun `clearAll removes new and old token files of every org`() = runTest {
        val storage = storage()
        storage.saveTokens(ORG, "access", "refresh", null)
        // An org of an earlier process, still in the old format and never opened here.
        seedLegacy(OTHER_ORG, mapOf("refresh_token" to "old"))
        raw("studapp_ical_keys")

        storage.clearAll()

        assertEquals(listOf("studapp_ical_keys.xml"), sharedPrefs.list().orEmpty().toList())
        assertNull(storage().getAccessToken(ORG))
        assertNull(storage().getRefreshToken(OTHER_ORG))
    }

    @Test
    fun `a keystore that fails for now ends no session, and signing out still deletes the tokens`() = runTest {
        storage().saveTokens(ORG, "access", "refresh", null)
        cipher.failure = ProviderException("busy")
        val storage = storage()
        val resets = mutableListOf<String>()
        storage.onStoreReset = { resets += it }

        assertThrows<KeystoreUnavailableException> { storage.getAccessToken(ORG) }
        assertEquals(listOf(ORG), storage.signedInOrgIds())
        cipher.failure = null
        assertEquals("access", storage.getAccessToken(ORG))

        cipher.failure = ProviderException("busy")
        val next = storage()
        next.clearTokens(ORG)
        cipher.failure = null
        assertNull(next.getAccessToken(ORG))
        assertEquals(emptyList<String>(), resets)
    }

    @Test
    fun `clearing one org leaves the others`() = runTest {
        val storage = storage()
        storage.saveTokens(ORG, "a", "r", null)
        storage.saveTokens(OTHER_ORG, "a2", "r2", null)

        storage.clearTokens(ORG)

        assertNull(storage.getAccessToken(ORG))
        assertEquals("a2", storage().getAccessToken(OTHER_ORG))
    }

    private companion object {
        const val ORG = "studip.example.org"
        const val OTHER_ORG = "localhost:8032"
        const val TOKEN_URL = "https://studip.example.org/token"
        const val CLIENT_ID = "7"
        const val REVOCATION_URL = "https://studip.example.org/revoke"
        const val DEVICE_ID = "0f8b2c1e-2a3b-4c5d-8e9f-0a1b2c3d4e5f"
        val SIGN_IN = StoredSignIn(
            accessToken = "access",
            refreshToken = "refresh",
            accessExpiresAtMs = 4_102_444_800_000,
            tokenUrl = TOKEN_URL,
            clientId = CLIENT_ID,
            revocationUrl = REVOCATION_URL,
            deviceKey = "key-1",
        )
    }
}
