// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.content.Context
import android.content.SharedPreferences

/**
 * Storage for the personal Stud.IP iCal key, one per organisation. The key is a
 * read secret for the user's calendar, so it never lives in plain preferences.
 */
interface IcalKeyStore {
    fun get(orgId: String): String?
    fun put(orgId: String, key: String)

    /** Deletes every key for good; none comes back after the app was killed. */
    fun clear()
}

/**
 * [IcalKeyStore] on Keystore-sealed preferences ([openSecurePreferences]; a
 * file of the old `EncryptedSharedPreferences` format is migrated on first use).
 */
class EncryptedIcalKeyStore internal constructor(
    private val deleteStore: (name: String) -> Unit,
    private val openStore: (name: String, onReset: () -> Unit) -> SharedPreferences,
) : IcalKeyStore {
    constructor(context: Context) : this(
        deleteStore = { context.deleteSharedPreferences(it) },
        openStore = { name, onReset -> openSecurePreferences(context, name, onReset) },
    )

    // A store the keystore can no longer decrypt is recreated empty; the user
    // simply enters the key again, so there is nobody to tell.
    private val prefs: SharedPreferences by lazy { openStore(FILE_NAME) {} }

    override fun get(orgId: String): String? = prefs.getString(orgId, null)

    override fun put(orgId: String, key: String) {
        prefs.edit().putString(orgId, key).apply()
    }

    override fun clear() {
        val cleared = try {
            prefs.edit().clear().commit()
        } catch (_: KeystoreUnavailableException) {
            false
        }
        if (!cleared) deleteStore(FILE_NAME)
    }

    internal companion object {
        const val FILE_NAME = "studapp_ical_keys"
    }
}

/** One-time move of iCal keys that older versions kept in plain preferences. */
internal object IcalKeyMigration {
    const val LEGACY_PREFIX = "ical_key_"

    /**
     * Copies every legacy entry of [plaintext] (preference name to value) into
     * [store] unless the store already holds a key for that organisation, and
     * returns the legacy preference names that must now be deleted.
     */
    fun migrate(plaintext: Map<String, Any?>, store: IcalKeyStore): List<String> {
        val legacy = plaintext.filterKeys { it.startsWith(LEGACY_PREFIX) }
        legacy.forEach { (name, value) ->
            val orgId = name.removePrefix(LEGACY_PREFIX)
            val key = (value as? String).orEmpty()
            if (key.isNotEmpty() && orgId.isNotEmpty() && store.get(orgId) == null) store.put(orgId, key)
        }
        return legacy.keys.toList()
    }
}
