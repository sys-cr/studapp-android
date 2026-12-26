// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlinx.coroutines.CancellationException

/**
 * Opens the secret store [name] – [SealedPreferences] over a plain preferences
 * file – moving an old `EncryptedSharedPreferences` file of the same name
 * over first, and survives a keystore that can no longer decrypt either.
 *
 * Migration: a file still in the old format ([LegacyEncryptedPreferences])
 * is read with every key it holds, and replaced in one `commit()` by the same
 * entries sealed with the new key. The write is atomic, so the file is either
 * old or new, and a new file is never migrated again.
 *
 * Recovery: after a device restore, a lock-screen change on some vendors or a
 * keystore bug the content is unreadable. Crashing on every start would
 * leave only a reinstall, so the file is emptied and [onReset] tells the
 * owner that what was stored is gone (for tokens: the session has ended).
 * A Keystore that only fails for now changes nothing: the call throws
 * [KeystoreUnavailableException] and the next one tries again.
 *
 * [ops] holds the file, keystore and old-format side, so migration and
 * recovery are testable without a keystore.
 */
internal fun openSecurePreferences(name: String, onReset: () -> Unit, ops: SecureStoreOps): SharedPreferences {
    val raw = ops.raw(name)
    if (LegacyEncryptedPreferences.isLegacy(raw.all)) migrate(name, raw, onReset, ops)
    // An unreadable file has been emptied by then; an empty store always opens.
    return recovering(name, onReset, ops) { SealedPreferences(name, raw, ops.cipher) }
        ?: SealedPreferences(name, raw, ops.cipher)
}

/** The file, keystore and old-format operations behind [openSecurePreferences]. */
internal class SecureStoreOps(
    val raw: (name: String) -> SharedPreferences,
    val cipher: ValueCipher,
    val readLegacy: (name: String) -> Map<String, Any>,
    val log: (String) -> Unit,
)

private fun migrate(name: String, raw: SharedPreferences, onReset: () -> Unit, ops: SecureStoreOps) {
    val legacy = recovering(name, onReset, ops) { ops.readLegacy(name) }
    val editor = raw.edit().clear()
    // Unreadable: the cleared file is all that is left (the reset is reported).
    legacy?.forEach { (key, value) -> editor.putString(key, seal(name, key, value, ops.cipher)) }
    // Not written (disk full): the old file is still intact, the next open tries again.
    check(editor.commit()) { "secure store $name: migration not written" }
}

/**
 * Runs [open]; when the content is lost, logs, reports the reset and returns
 * null so the caller continues with an empty file.
 */
// Tink and the keystore throw a zoo of checked and runtime types (AEADBadTag,
// KeyStoreException, InvalidProtocolBuffer, ProviderException);
// [meansContentLost] sorts them.
@Suppress("TooGenericExceptionCaught")
private fun <T> recovering(name: String, onReset: () -> Unit, ops: SecureStoreOps, open: () -> T): T? = try {
    open()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (busy: KeystoreUnavailableException) {
    throw busy
} catch (unreadable: Exception) {
    if (!unreadable.meansContentLost()) throw KeystoreUnavailableException(unreadable)
    ops.log("secure store $name unreadable, recreating: ${unreadable::class.simpleName}")
    ops.raw(name).edit().clear().commit()
    onReset()
    null
}

/** [openSecurePreferences] with the real keystore and file system. */
internal fun openSecurePreferences(context: Context, name: String, onReset: () -> Unit): SharedPreferences =
    openSecurePreferences(
        name = name,
        onReset = onReset,
        ops = SecureStoreOps(
            raw = { context.getSharedPreferences(it, Context.MODE_PRIVATE) },
            cipher = sharedCipher,
            readLegacy = { LegacyEncryptedPreferences.read(context, it) },
            log = { Log.w(TAG, it) },
        ),
    )

// One key and one cached key reference for every store in the process.
private val sharedCipher by lazy { KeystoreValueCipher() }

private const val TAG = "SecurePrefs"
