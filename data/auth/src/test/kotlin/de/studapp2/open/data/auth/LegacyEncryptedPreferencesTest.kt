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
import java.nio.ByteBuffer

/**
 * The plaintext layout of the old `EncryptedSharedPreferences` values. That
 * the real library's files decrypt is shown in the app's Robolectric
 * migration test, against the library itself.
 */
class LegacyEncryptedPreferencesTest {

    private fun plain(type: Int, fill: ByteBuffer.() -> Unit): ByteArray =
        ByteBuffer.allocate(256).putInt(type).apply(fill).let { it.array().copyOf(it.position()) }

    private fun ByteBuffer.string(text: String) {
        val bytes = text.encodeToByteArray()
        putInt(bytes.size)
        put(bytes)
    }

    @Test
    fun `every value type of the old format decodes`() {
        val decode = LegacyEncryptedPreferences::decodeValue
        assertEquals("tökén", decode(plain(0) { string("tökén") }))
        assertEquals(
            setOf("a", "bc"),
            decode(
                plain(1) {
                    string("a")
                    string("bc")
                },
            ),
        )
        assertEquals(7, decode(plain(2) { putInt(7) }))
        assertEquals(4_102_444_800_000, decode(plain(3) { putLong(4_102_444_800_000) }))
        assertEquals(0.25f, decode(plain(4) { putFloat(0.25f) }))
        assertEquals(true, decode(plain(5) { put(1) }))
        assertEquals(false, decode(plain(5) { put(0) }))
        assertNull(decode(plain(0) { string("__NULL__") }))
        assertNull(decode(plain(1) { string("__NULL__") }))
        assertThrows<IllegalArgumentException> { decode(plain(9) {}) }
    }

    @Test
    fun `entries are decrypted by name and value, the keysets skipped`() {
        val raw = mapOf(
            LegacyEncryptedPreferences.KEY_KEYSET to "k",
            LegacyEncryptedPreferences.VALUE_KEYSET to "v",
            "enc-device" to "val-device",
            "enc-expiry" to "val-expiry",
            "enc-null" to "val-null",
        )
        val names = mapOf("enc-device" to "device_id", "enc-expiry" to "access_token_expiry", "enc-null" to "x")
        val values = mapOf(
            "val-device" to plain(0) { string("uuid") },
            "val-expiry" to plain(3) { putLong(42) },
            "val-null" to plain(0) { string("__NULL__") },
        )
        val seenNames = mutableListOf<String>()

        val decoded = LegacyEncryptedPreferences.decode(
            raw = raw,
            decryptName = { names.getValue(it).encodeToByteArray() },
            decryptValue = { storedName, value ->
                seenNames += storedName
                values.getValue(value)
            },
        )

        assertEquals(mapOf("device_id" to "uuid", "access_token_expiry" to 42L), decoded)
        // The value is bound to the stored (encrypted) name, as the library does it.
        assertEquals(setOf("enc-device", "enc-expiry", "enc-null"), seenNames.toSet())
    }

    @Test
    fun `old files are recognised by their keysets`() {
        assertTrue(LegacyEncryptedPreferences.isLegacy(mapOf(LegacyEncryptedPreferences.KEY_KEYSET to "k")))
        assertTrue(LegacyEncryptedPreferences.isLegacy(mapOf(LegacyEncryptedPreferences.VALUE_KEYSET to "v")))
        assertFalse(LegacyEncryptedPreferences.isLegacy(mapOf("device_id" to "sealed")))
    }
}
