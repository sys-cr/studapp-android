// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.storage

import android.app.Application
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import de.studapp2.open.data.auth.AuthService
import de.studapp2.open.data.auth.EncryptedIcalKeyStore
import de.studapp2.open.data.auth.TokenStorage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.security.KeyStore

/**
 * The token and iCal-key stores of earlier app versions, written by the real
 * (deprecated) `EncryptedSharedPreferences`, open in the new Keystore-sealed
 * stores: every entry arrives, and the old format is gone from the file.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class LegacySecretStoreMigrationTest {

    private val context: Application = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() = FakeAndroidKeyStore.install()

    @Suppress("DEPRECATION") // The old library is what earlier versions wrote with.
    private fun legacyStore(name: String): SharedPreferences = EncryptedSharedPreferences.create(
        context,
        name,
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    private fun fileText(name: String) = File(context.applicationInfo.dataDir, "shared_prefs/$name.xml").readText()

    @Test
    fun `an old token store moves over with every key and leaves no old format behind`() {
        legacyStore("studapp_tokens_$ORG").edit()
            .putString("access_token", "access-$SECRET")
            .putString("refresh_token", "refresh-$SECRET")
            .putLong("access_token_expiry", EXPIRY)
            .putString("oauth_token_url", "https://studip.example.org/token")
            .putString("oauth_client_id", "7")
            .putString("device_id", DEVICE_ID)
            .commit()

        val tokens = TokenStorage(context)

        assertEquals("access-$SECRET", tokens.getAccessToken(ORG))
        assertEquals("refresh-$SECRET", tokens.getRefreshToken(ORG))
        assertEquals(EXPIRY, tokens.getAccessExpiry(ORG))
        assertEquals("https://studip.example.org/token", tokens.getTokenUrl(ORG))
        assertEquals("7", tokens.getClientId(ORG))
        assertEquals(DEVICE_ID, runBlocking { tokens.deviceId(ORG) })
        val onDisk = fileText("studapp_tokens_$ORG")
        assertFalse("old keysets left: $onDisk", onDisk.contains("__androidx_security_crypto"))
        assertFalse("a token in clear on disk", onDisk.contains(SECRET))
        // Another process reads the migrated file as it is.
        assertEquals("refresh-$SECRET", TokenStorage(context).getRefreshToken(ORG))
    }

    @Test
    fun `an old iCal key store moves over`() {
        legacyStore("studapp_ical_keys").edit().putString(ORG, "ical-$SECRET").commit()

        assertEquals("ical-$SECRET", EncryptedIcalKeyStore(context).get(ORG))
        assertFalse(fileText("studapp_ical_keys").contains("__androidx_security_crypto"))
    }

    @Test
    fun `an old token store the keystore lost is reset and ends the session`() {
        legacyStore("studapp_tokens_$ORG").edit().putString("refresh_token", "refresh-$SECRET").commit()
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(MasterKey.DEFAULT_MASTER_KEY_ALIAS)
        val tokens = TokenStorage(context)
        val auth = AuthService(context, tokens)

        assertNull(tokens.getRefreshToken(ORG))

        assertEquals(ORG, runBlocking { withTimeout(5_000) { auth.sessionExpired.first() } })
        assertFalse(fileText("studapp_tokens_$ORG").contains("__androidx_security_crypto"))
    }

    private companion object {
        const val ORG = "studip.example.org"
        const val SECRET = "SECRET-7f3a"
        const val EXPIRY = 4_102_444_800_000
        const val DEVICE_ID = "0f8b2c1e-2a3b-4c5d-8e9f-0a1b2c3d4e5f"
    }
}
