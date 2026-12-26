// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.content.SharedPreferences
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

/** Authenticated encryption of single preference values; see [KeystoreValueCipher]. */
internal interface ValueCipher {
    /** Encrypts [plain] bound to [aad]; the result carries everything [decrypt] needs. */
    fun encrypt(plain: ByteArray, aad: ByteArray): ByteArray

    /** The plaintext of [sealed]; throws when it was not sealed by this key for [aad]. */
    fun decrypt(sealed: ByteArray, aad: ByteArray): ByteArray

    /** Another value once [encrypt] had to replace the key: what the old one sealed no longer opens. */
    val keyVersion: Int
}

/**
 * [SharedPreferences] whose values are encrypted by [cipher] in the plain
 * preferences file [raw]. Key names stay readable (they are fixed names, or
 * the site id that the token file's name carries anyway); every value is
 * sealed with AES-GCM and bound to its file and key, so values cannot be
 * swapped between entries or files unnoticed.
 *
 * All values are decrypted when the store is opened – a store the key can no
 * longer open fails right there, as one unit, instead of entry by entry later
 * ([openSecurePreferences] recreates it). Reads are served from memory.
 *
 * Writes behave like the platform's: an editor collects changes, `clear()`
 * applies before the puts, `commit()` writes synchronously and reports
 * success, `apply()` writes in the background.
 */
internal class SealedPreferences(
    private val name: String,
    private val raw: SharedPreferences,
    private val cipher: ValueCipher,
) : SharedPreferences {

    /** The key all values of the file are sealed with. */
    private var sealedWith = cipher.keyVersion

    private val values: MutableMap<String, Any> = ConcurrentHashMap(
        raw.all.mapValues { (key, stored) ->
            val text = requireNotNull(stored as? String) { "not a sealed value: ${stored?.javaClass?.simpleName}" }
            SealedValue.decode(cipher.decrypt(Base64.getDecoder().decode(text), aad(name, key)).decodeToString())
        },
    )

    override fun getAll(): Map<String, *> =
        values.mapValues { (_, value) -> if (value is Set<*>) value.toSet() else value }

    override fun getString(key: String, defValue: String?): String? = values[key] as String? ?: defValue

    override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? {
        val stored = values[key] as Set<*>? ?: return defValues
        return stored.filterIsInstance<String>().toSet()
    }

    override fun getInt(key: String, defValue: Int): Int = values[key] as Int? ?: defValue

    override fun getLong(key: String, defValue: Long): Long = values[key] as Long? ?: defValue

    override fun getFloat(key: String, defValue: Float): Float = values[key] as Float? ?: defValue

    override fun getBoolean(key: String, defValue: Boolean): Boolean = values[key] as Boolean? ?: defValue

    override fun contains(key: String): Boolean = values.containsKey(key)

    override fun edit(): SharedPreferences.Editor = Editor()

    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener,
    ) = throw UnsupportedOperationException("sealed preferences have no change listeners")

    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener,
    ) = Unit

    private inner class Editor : SharedPreferences.Editor {
        // null marks a removal; the last change of a key wins.
        private val changes = LinkedHashMap<String, Any?>()
        private var clearFirst = false

        private fun change(key: String, value: Any?) = apply { changes[key] = value }

        override fun putString(key: String, value: String?) = change(key, value)

        override fun putStringSet(key: String, values: Set<String>?) = change(key, values?.toSet())

        override fun putInt(key: String, value: Int) = change(key, value)

        override fun putLong(key: String, value: Long) = change(key, value)

        override fun putFloat(key: String, value: Float) = change(key, value)

        override fun putBoolean(key: String, value: Boolean) = change(key, value)

        override fun remove(key: String) = change(key, null)

        override fun clear() = apply { clearFirst = true }

        // Under one lock with the memory update, so the file sees writes in the same order.
        override fun commit(): Boolean = synchronized(this@SealedPreferences) { write().commit() }

        override fun apply() = synchronized(this@SealedPreferences) { write().apply() }

        /** Updates memory and returns the raw editor holding the sealed changes, not yet written. */
        private fun write(): SharedPreferences.Editor {
            // Seal first: a cipher failure must leave memory and file untouched.
            val sealed = sealed(changes, if (clearFirst) emptyMap() else values - changes.keys)
            val editor = raw.edit()
            if (clearFirst) {
                editor.clear()
                values.clear()
            }
            changes.forEach { (key, value) -> if (value == null) values.remove(key) else values[key] = value }
            changes.filterValues { it == null }.keys.forEach(editor::remove)
            sealed.forEach(editor::putString)
            return editor
        }

        /** [changed] sealed; after a change of the key also the [unchanged] ones, which the old key holds. */
        private fun sealed(changed: Map<String, Any?>, unchanged: Map<String, Any>): Map<String, String> {
            val sealed = sealAll(changed)
            val version = cipher.keyVersion
            if (version == sealedWith) return sealed
            return sealAll(unchanged + changed).also { sealedWith = version }
        }

        private fun sealAll(entries: Map<String, Any?>): Map<String, String> = entries
            .mapNotNull { (key, value) -> value?.let { key to seal(name, key, it, cipher) } }
            .toMap()
    }
}

/** [value] as stored in the raw file under [key] of the store [name]. */
internal fun seal(name: String, key: String, value: Any, cipher: ValueCipher): String =
    Base64.getEncoder().encodeToString(cipher.encrypt(SealedValue.encode(value).encodeToByteArray(), aad(name, key)))

/** Binds a value to its file and key. */
private fun aad(name: String, key: String): ByteArray = "$name\u0000$key".encodeToByteArray()

/** The typed plaintext of a value: one type letter, then the value as text. */
internal object SealedValue {
    fun encode(value: Any): String = when (value) {
        is String -> "s$value"
        is Int -> "i$value"
        is Long -> "l$value"
        is Float -> "f$value"
        is Boolean -> "b$value"
        is Set<*> -> "S" + JsonArray(value.map { JsonPrimitive(it as String) })
        else -> throw IllegalArgumentException("no preference type: ${value::class.simpleName}")
    }

    fun decode(text: String): Any {
        val payload = text.drop(1)
        return when (text.firstOrNull()) {
            's' -> payload
            'i' -> payload.toInt()
            'l' -> payload.toLong()
            'f' -> payload.toFloat()
            'b' -> payload.toBooleanStrict()
            'S' -> Json.parseToJsonElement(payload).jsonArray.map { it.jsonPrimitive.content }.toSet()
            else -> throw IllegalArgumentException("unknown value type")
        }
    }
}
