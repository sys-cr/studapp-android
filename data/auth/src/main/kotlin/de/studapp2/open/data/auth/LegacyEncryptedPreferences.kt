// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.content.Context
import com.google.crypto.tink.Aead
import com.google.crypto.tink.DeterministicAead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.daead.DeterministicAeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import java.nio.ByteBuffer
import java.util.Base64

/**
 * Reads a preferences file written by the deprecated
 * `androidx.security:security-crypto` `EncryptedSharedPreferences`, which
 * earlier versions of the app used for tokens and iCal keys. Only the
 * one-time migration in [openSecurePreferences] calls it.
 *
 * The format, as that library writes it: the file holds two Tink keysets
 * (AES256-SIV for key names, AES256-GCM for values), each encrypted by the
 * keystore key `_androidx_security_master_key_`. A key name is stored as
 * Base64 of its deterministic encryption (associated data: the file name); a
 * value as Base64 of its AEAD encryption (associated data: the stored,
 * encrypted key name) over `type id (int) · payload`.
 */
internal object LegacyEncryptedPreferences {
    const val KEY_KEYSET = "__androidx_security_crypto_encrypted_prefs_key_keyset__"
    const val VALUE_KEYSET = "__androidx_security_crypto_encrypted_prefs_value_keyset__"
    private const val MASTER_KEY_URI = "android-keystore://_androidx_security_master_key_"
    private const val NULL_VALUE = "__NULL__"

    // The library's EncryptedType ids.
    private const val TYPE_STRING = 0
    private const val TYPE_STRING_SET = 1
    private const val TYPE_INT = 2
    private const val TYPE_LONG = 3
    private const val TYPE_FLOAT = 4
    private const val TYPE_BOOLEAN = 5

    /** True when [entries] (a raw preferences file) is in the old format. */
    fun isLegacy(entries: Map<String, *>): Boolean = KEY_KEYSET in entries || VALUE_KEYSET in entries

    /** Every entry of the old file [name], decrypted; throws when the keystore can no longer open it. */
    fun read(context: Context, name: String): Map<String, Any> {
        DeterministicAeadConfig.register()
        AeadConfig.register()
        val names = keyset(context, name, KEY_KEYSET, "AES256_SIV").getPrimitive(DeterministicAead::class.java)
        val values = keyset(context, name, VALUE_KEYSET, "AES256_GCM").getPrimitive(Aead::class.java)
        val fileAad = name.encodeToByteArray()
        return decode(
            raw = context.getSharedPreferences(name, Context.MODE_PRIVATE).all,
            decryptName = { names.decryptDeterministically(base64(it), fileAad) },
            decryptValue = { storedName, value -> values.decrypt(base64(value), storedName.encodeToByteArray()) },
        )
    }

    private fun keyset(context: Context, file: String, alias: String, template: String): KeysetHandle =
        AndroidKeysetManager.Builder()
            .withKeyTemplate(KeyTemplates.get(template))
            .withSharedPref(context, alias, file)
            .withMasterKeyUri(MASTER_KEY_URI)
            .build()
            .keysetHandle

    // The library writes Base64 with or without line breaks depending on its version.
    private fun base64(text: String): ByteArray = Base64.getMimeDecoder().decode(text)

    /**
     * The entries of the raw file [raw] with names and values decrypted by the
     * given functions. Separate from [read] so the format is testable without
     * a keystore.
     */
    fun decode(
        raw: Map<String, *>,
        decryptName: (stored: String) -> ByteArray,
        decryptValue: (storedName: String, value: String) -> ByteArray,
    ): Map<String, Any> = raw
        .filterKeys { it != KEY_KEYSET && it != VALUE_KEYSET }
        .mapNotNull { (storedName, stored) ->
            val key = decryptName(storedName).decodeToString()
            val text = requireNotNull(stored as? String) { "unexpected stored value type" }
            val value = decodeValue(decryptValue(storedName, text))
            if (key == NULL_VALUE || value == null) null else key to value
        }
        .toMap()

    /** A decrypted value: the type id, then the payload; null for a stored null. */
    fun decodeValue(plain: ByteArray): Any? {
        val buffer = ByteBuffer.wrap(plain)
        return when (val type = buffer.getInt()) {
            TYPE_STRING -> buffer.string(buffer.getInt()).takeUnless { it == NULL_VALUE }
            TYPE_STRING_SET -> buildSet { while (buffer.hasRemaining()) add(buffer.string(buffer.getInt())) }
                .takeUnless { it == setOf(NULL_VALUE) }
            TYPE_INT -> buffer.getInt()
            TYPE_LONG -> buffer.getLong()
            TYPE_FLOAT -> buffer.getFloat()
            TYPE_BOOLEAN -> buffer.get() != 0.toByte()
            else -> throw IllegalArgumentException("unknown value type $type")
        }
    }

    private fun ByteBuffer.string(length: Int): String {
        val bytes = ByteArray(length)
        get(bytes)
        return bytes.decodeToString()
    }
}
