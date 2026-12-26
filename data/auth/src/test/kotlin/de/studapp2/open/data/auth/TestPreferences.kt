// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.content.SharedPreferences
import java.security.GeneralSecurityException
import java.security.MessageDigest

/**
 * A plain preferences file in memory, standing in for one in `shared_prefs`.
 * [entries] is what the file holds on disk; [commits] counts the writes.
 */
internal class InMemoryPreferences(initial: Map<String, Any> = emptyMap()) : SharedPreferences {
    val entries = LinkedHashMap<String, Any>(initial)
    var commits = 0
        private set

    /** When false, `commit()` fails like a full disk and nothing is written. */
    var writable = true

    override fun getAll(): Map<String, *> = LinkedHashMap(entries)

    override fun getString(key: String, defValue: String?): String? = entries[key] as String? ?: defValue

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? =
        entries[key] as Set<String>? ?: defValues

    override fun getInt(key: String, defValue: Int): Int = entries[key] as Int? ?: defValue

    override fun getLong(key: String, defValue: Long): Long = entries[key] as Long? ?: defValue

    override fun getFloat(key: String, defValue: Float): Float = entries[key] as Float? ?: defValue

    override fun getBoolean(key: String, defValue: Boolean): Boolean = entries[key] as Boolean? ?: defValue

    override fun contains(key: String): Boolean = key in entries

    override fun edit(): SharedPreferences.Editor = Editor()

    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener,
    ) = Unit

    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener,
    ) = Unit

    private inner class Editor : SharedPreferences.Editor {
        private val changes = LinkedHashMap<String, Any?>()
        private var clearFirst = false

        private fun change(key: String, value: Any?) = apply { changes[key] = value }

        override fun putString(key: String, value: String?) = change(key, value)

        override fun putStringSet(key: String, values: Set<String>?) = change(key, values)

        override fun putInt(key: String, value: Int) = change(key, value)

        override fun putLong(key: String, value: Long) = change(key, value)

        override fun putFloat(key: String, value: Float) = change(key, value)

        override fun putBoolean(key: String, value: Boolean) = change(key, value)

        override fun remove(key: String) = change(key, null)

        override fun clear() = apply { clearFirst = true }

        override fun commit(): Boolean {
            if (!writable) return false
            if (clearFirst) entries.clear()
            changes.forEach { (key, value) -> if (value == null) entries.remove(key) else entries[key] = value }
            commits++
            return true
        }

        override fun apply() {
            commit()
        }
    }
}

/**
 * A stand-in for the keystore cipher: readable framing, but it checks the key
 * generation and the associated data like AES-GCM does. [loseKey] simulates a
 * keystore that lost its key – everything sealed before fails to open.
 */
internal class FakeCipher : ValueCipher {
    private var generation: Byte = 1

    /** Thrown by every call while set: the Keystore does not answer for now. */
    var failure: Exception? = null

    override val keyVersion: Int get() = generation.toInt()

    fun loseKey() {
        generation++
    }

    override fun encrypt(plain: ByteArray, aad: ByteArray): ByteArray {
        failure?.let { throw it }
        return byteArrayOf(generation) + digest(aad) + plain.reversedArray()
    }

    override fun decrypt(sealed: ByteArray, aad: ByteArray): ByteArray {
        failure?.let { throw it }
        if (sealed.size < HEADER || sealed[0] != generation) throw GeneralSecurityException("wrong key")
        if (!sealed.copyOfRange(1, HEADER).contentEquals(digest(aad))) throw GeneralSecurityException("wrong aad")
        return sealed.copyOfRange(HEADER, sealed.size).reversedArray()
    }

    private fun digest(aad: ByteArray) = MessageDigest.getInstance("SHA-256").digest(aad).copyOf(DIGEST)

    private companion object {
        const val DIGEST = 8
        const val HEADER = 1 + DIGEST
    }
}
