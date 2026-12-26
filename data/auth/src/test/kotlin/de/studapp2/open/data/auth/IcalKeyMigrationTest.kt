// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class IcalKeyMigrationTest {

    private class FakeStore(val values: MutableMap<String, String> = mutableMapOf()) : IcalKeyStore {
        override fun get(orgId: String) = values[orgId]
        override fun put(orgId: String, key: String) {
            values[orgId] = key
        }
        override fun clear() = values.clear()
    }

    @Test
    fun `plaintext keys move into the store and are marked for deletion`() {
        val store = FakeStore()
        val toDelete = IcalKeyMigration.migrate(
            mapOf("ical_key_org1" to "abcd1234", "theme" to "dark", "favorite_mensa_org1" to 7),
            store,
        )
        assertEquals(mapOf("org1" to "abcd1234"), store.values)
        assertEquals(listOf("ical_key_org1"), toDelete)
    }

    @Test
    fun `an existing encrypted key is never overwritten by a stale plaintext copy`() {
        val store = FakeStore(mutableMapOf("org1" to "newkey01"))
        val toDelete = IcalKeyMigration.migrate(mapOf("ical_key_org1" to "oldkey01"), store)
        assertEquals("newkey01", store.get("org1"))
        assertEquals(listOf("ical_key_org1"), toDelete)
    }

    @Test
    fun `empty legacy values are dropped without being stored`() {
        val store = FakeStore()
        val toDelete = IcalKeyMigration.migrate(mapOf("ical_key_org1" to ""), store)
        assertEquals(emptyMap<String, String>(), store.values)
        assertEquals(listOf("ical_key_org1"), toDelete)
    }

    @Test
    fun `a non-text value or a name without org is dropped without being stored`() {
        val store = FakeStore()
        val toDelete = IcalKeyMigration.migrate(mapOf("ical_key_org1" to 1234, "ical_key_" to "abcd1234"), store)
        assertEquals(emptyMap<String, String>(), store.values)
        assertEquals(listOf("ical_key_org1", "ical_key_"), toDelete)
    }

    @Test
    fun `nothing to migrate leaves the store untouched`() {
        val store = FakeStore()
        assertEquals(emptyList<String>(), IcalKeyMigration.migrate(mapOf("theme" to "dark"), store))
        assertEquals(emptyMap<String, String>(), store.values)
    }

    @Test
    fun `the sealed iCal store keeps keys per org and clears them all`() {
        val file = InMemoryPreferences()
        val ops = SecureStoreOps(raw = { file }, cipher = FakeCipher(), readLegacy = { emptyMap() }, log = {})
        val store = EncryptedIcalKeyStore({}) { name, onReset -> openSecurePreferences(name, onReset, ops) }

        store.put("org1", "abcd1234")
        store.put("org2", "efgh5678")

        assertEquals("abcd1234", store.get("org1"))
        val reopened = EncryptedIcalKeyStore({}) { name, onReset -> openSecurePreferences(name, onReset, ops) }
        assertEquals("efgh5678", reopened.get("org2"))
        reopened.clear()
        assertEquals(emptyMap<String, Any>(), file.entries)
    }

    @Test
    fun `iCal keys the disk does not let go of are deleted with their file`() {
        val file = InMemoryPreferences()
        val ops = SecureStoreOps(raw = { file }, cipher = FakeCipher(), readLegacy = { emptyMap() }, log = {})
        val deleted = mutableListOf<String>()
        val store = EncryptedIcalKeyStore(deleted::add) { name, onReset -> openSecurePreferences(name, onReset, ops) }
        store.put("org1", "abcd1234")
        file.writable = false

        store.clear()

        assertEquals(listOf(EncryptedIcalKeyStore.FILE_NAME), deleted)
    }
}
