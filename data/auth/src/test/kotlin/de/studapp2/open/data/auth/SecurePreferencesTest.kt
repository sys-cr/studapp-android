// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.security.GeneralSecurityException
import java.security.ProviderException

/** Opening a secure store: migration from the old format and recovery from a lost key. */
class SecurePreferencesTest {
    private val files = mutableMapOf<String, InMemoryPreferences>()
    private val cipher = FakeCipher()
    private var resets = 0
    private var legacyReads = 0

    /** What the old library would decrypt from a legacy file; null: the keystore cannot open it. */
    private var legacyContent: Map<String, Any>? = null

    private val ops = SecureStoreOps(
        raw = { files.getOrPut(it) { InMemoryPreferences() } },
        cipher = cipher,
        readLegacy = {
            legacyReads++
            legacyContent ?: throw GeneralSecurityException("keyset unreadable")
        },
        log = {},
    )

    private fun open() = openSecurePreferences(NAME, { resets++ }, ops)

    /** A file as EncryptedSharedPreferences leaves it: keysets plus encrypted names and values. */
    private fun seedLegacyFile(content: Map<String, Any>?) {
        legacyContent = content
        files[NAME] = InMemoryPreferences(
            mapOf(
                LegacyEncryptedPreferences.KEY_KEYSET to "keyset-a",
                LegacyEncryptedPreferences.VALUE_KEYSET to "keyset-b",
                "ATx0c2VjcmV0LW5hbWU=" to "AVZhbHVlLWNpcGhlcnRleHQ=",
            ),
        )
    }

    @Test
    fun `values round-trip and never reach the file in clear`() {
        val store = open()
        store.edit()
            .putString("access_token", "secret-access")
            .putLong("access_token_expiry", 1_750_000_000_000)
            .putInt("count", 3)
            .putBoolean("flag", true)
            .putFloat("ratio", 0.5f)
            .putStringSet("scopes", setOf("api", "files"))
            .commit()

        val reopened = openSecurePreferences(NAME, { resets++ }, ops)

        assertEquals("secret-access", reopened.getString("access_token", null))
        assertEquals(1_750_000_000_000, reopened.getLong("access_token_expiry", -1))
        assertEquals(3, reopened.getInt("count", 0))
        assertTrue(reopened.getBoolean("flag", false))
        assertEquals(0.5f, reopened.getFloat("ratio", 0f))
        assertEquals(setOf("api", "files"), reopened.getStringSet("scopes", null))
        assertEquals(6, reopened.all.size)
        val onDisk = files.getValue(NAME).entries.values.joinToString()
        assertFalse("secret-access" in onDisk, onDisk)
        assertEquals(0, resets)
    }

    @Test
    fun `an editor applies clear first, then its changes, last change per key winning`() {
        val store = open()
        store.edit().putString("a", "1").putString("b", "2").commit()

        store.edit().putString("c", "3").clear().putString("a", "x").remove("a").putString("d", null).commit()

        assertEquals(mapOf("c" to "3"), store.all)
        assertEquals(setOf("c"), files.getValue(NAME).entries.keys)
    }

    @Test
    fun `a value moved to another entry is rejected`() {
        open().edit().putString("a", "1").putString("b", "2").commit()
        val raw = files.getValue(NAME).entries
        raw["a"] = raw.getValue("b")

        val store = open()

        assertNull(store.getString("a", null))
        assertEquals(1, resets)
    }

    @Test
    fun `a store the key can no longer open is emptied and reported instead of crashing`() {
        open().edit().putString("refresh_token", "r").commit()
        cipher.loseKey()

        val store = open()

        assertEquals(emptyMap<String, Any>(), store.all)
        assertEquals(emptyMap<String, Any>(), files.getValue(NAME).entries)
        assertEquals(1, resets)
        // The emptied store works with the new key.
        store.edit().putString("refresh_token", "r2").commit()
        assertEquals("r2", open().getString("refresh_token", null))
    }

    @Test
    fun `a keystore that fails for now leaves the store as it is`() {
        open().edit().putString("refresh_token", "r").commit()
        cipher.failure = ProviderException("keystore busy")

        assertThrows<KeystoreUnavailableException> { open() }

        cipher.failure = null
        assertEquals("r", open().getString("refresh_token", null))
        assertEquals(0, resets)
    }

    @Test
    fun `a write after the key was replaced seals the whole store anew`() {
        val store = open()
        store.edit().putString("device_id", "d").putString("refresh_token", "r").putString("gone", "x").commit()
        cipher.loseKey()

        store.edit().putString("refresh_token", "r2").remove("gone").commit()

        assertEquals(mapOf("device_id" to "d", "refresh_token" to "r2"), open().all)
        assertEquals(0, resets)
    }

    @Test
    fun `an old file is migrated with every key it holds and the old content is gone`() {
        val content = mapOf(
            "access_token" to "a",
            "refresh_token" to "r",
            "access_token_expiry" to 42L,
            "oauth_token_url" to "https://studip.example.org/token",
            "oauth_client_id" to "7",
            "device_id" to "0f8b2c1e-2a3b-4c5d-8e9f-0a1b2c3d4e5f",
            "some_future_key" to true,
        )
        seedLegacyFile(content)

        val store = open()

        assertEquals(content, store.all)
        val raw = files.getValue(NAME).entries
        assertEquals(content.keys, raw.keys, "old keysets and encrypted names left behind")
        assertFalse(LegacyEncryptedPreferences.isLegacy(raw))
        assertEquals(1, files.getValue(NAME).commits, "migration is one atomic write")
        assertEquals(0, resets)
    }

    @Test
    fun `the migration runs once`() {
        seedLegacyFile(mapOf("device_id" to "d"))
        open()
        open().edit().putString("device_id", "changed").commit()

        val third = open()

        assertEquals(1, legacyReads)
        assertEquals("changed", third.getString("device_id", null))
    }

    @Test
    fun `a failed migration write keeps the old file for the next start`() {
        seedLegacyFile(mapOf("device_id" to "d"))
        files.getValue(NAME).writable = false

        assertThrows<IllegalStateException> { open() }
        files.getValue(NAME).writable = true
        assertEquals("d", open().getString("device_id", null))
        assertEquals(2, legacyReads)
    }

    @Test
    fun `an old file the keystore cannot decrypt is reset and reported`() {
        seedLegacyFile(content = null)

        val store = open()

        assertEquals(emptyMap<String, Any>(), store.all)
        assertEquals(emptyMap<String, Any>(), files.getValue(NAME).entries)
        assertEquals(1, resets)
        assertEquals(0, open().all.size)
        assertEquals(1, legacyReads, "a reset file is not migrated again")
    }

    private companion object {
        const val NAME = "studapp_tokens_studip.example.org"
    }
}
