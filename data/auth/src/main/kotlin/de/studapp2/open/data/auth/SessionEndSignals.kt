// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow

/**
 * The two ways a session ends without the user asking: [expired] (no refresh
 * possible, store unreadable) and [revoked] (the site refused the refresh).
 *
 * A refresh often fails inside a background worker, in a process where no
 * screen is listening. A plain event would be lost there, and the app would
 * only notice at the next `401` in the UI. So each signal is written down
 * first and handed to the next listener – in this process or, after process
 * death, in the next one.
 */
internal class SessionEndSignals(context: Context) {
    private val prefs: SharedPreferences by lazy { context.getSharedPreferences(FILE, Context.MODE_PRIVATE) }

    val expired = PendingSignal({ prefs }, KEY_EXPIRED)
    val revoked = PendingSignal({ prefs }, KEY_REVOKED)
    val blocked = PendingSignal({ prefs }, KEY_BLOCKED)
    val privileged = PendingSignal({ prefs }, KEY_PRIVILEGED)
    val attestationRequired = PendingSignal({ prefs }, KEY_ATTESTATION_REQUIRED)
    val attestationInvalid = PendingSignal({ prefs }, KEY_ATTESTATION_INVALID)

    /** Drops every pending signal: a new session supersedes them, a sign-out handles them. */
    fun discardAll() {
        expired.discard()
        revoked.discard()
        blocked.discard()
        privileged.discard()
        attestationRequired.discard()
        attestationInvalid.discard()
    }

    internal companion object {
        const val FILE = "studapp_session_signals"
        const val KEY_EXPIRED = "expired"
        const val KEY_REVOKED = "revoked"
        const val KEY_BLOCKED = "blocked"
        const val KEY_PRIVILEGED = "privileged"
        const val KEY_ATTESTATION_REQUIRED = "attestation_required"
        const val KEY_ATTESTATION_INVALID = "attestation_invalid"
    }
}

/**
 * One session-end signal that waits until somebody handles it, exactly once.
 *
 * [raise] persists the site id (with `commit()`, so it survives the process
 * being killed right after a background refresh) and publishes it. Every
 * collector of [signals] – also one that starts later, also one in the next
 * process – first sees what is pending; the first to take it clears it, so a
 * second collector, a later one or the next start do not handle it again.
 * Raised several times before anybody listened, it is handled once.
 */
internal class PendingSignal(openPrefs: () -> SharedPreferences, private val key: String) {
    private val prefs by lazy(openPrefs)

    // A raise counter makes each raise a new value: the same site raised again
    // after the first was taken must not be swallowed by StateFlow's equality.
    private data class Pending(val siteId: String, val raise: Long)

    private val pending: MutableStateFlow<Pending?> by lazy {
        MutableStateFlow(prefs.getString(key, null)?.takeIf { it.isNotEmpty() }?.let { Pending(it, 0) })
    }
    private var raises = 0L

    /** Records that the session of [siteId] has ended and wakes the collectors. */
    fun raise(siteId: String) = synchronized(this) {
        prefs.edit().putString(key, siteId).commit()
        pending.value = Pending(siteId, ++raises)
    }

    /** The site ids of ended sessions, each delivered to one collector only. */
    val signals: Flow<String> = flow {
        pending.collect { signal -> if (signal != null && take(signal)) emit(signal.siteId) }
    }

    /** Drops what is pending without handling it. */
    fun discard() = synchronized(this) {
        prefs.edit().remove(key).commit()
        pending.value = null
    }

    private fun take(signal: Pending): Boolean = synchronized(this) {
        if (pending.value != signal) return false
        prefs.edit().remove(key).commit()
        pending.value = null
        true
    }
}
