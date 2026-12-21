// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.content.Context
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent

/**
 * Remembers that the next sign-in must not reuse the browser's session.
 *
 * Sign-in runs in a Custom Tab that shares the browser's cookies. After an
 * explicit sign-out those cookies still hold the Stud.IP / Shibboleth session:
 * on a shared device the next sign-in would log in as the previous person
 * without asking. So the first sign-in after a sign-out opens an ephemeral tab,
 * where the credentials have to be entered again.
 */
internal class FreshSignIn(private val context: Context) {
    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    fun isRequired(): Boolean = prefs.getBoolean(KEY, false)

    /** Called on sign-out. */
    fun require() {
        prefs.edit().putBoolean(KEY, true).apply()
    }

    /** Called after a successful sign-in. */
    fun clear() {
        prefs.edit().remove(KEY).apply()
    }

    /**
     * Asks for an ephemeral tab where the default browser supports it. Where it
     * does not, the tab stays as it is – the privacy text says the browser
     * session outlives the sign-out.
     */
    fun applyTo(builder: CustomTabsIntent.Builder): CustomTabsIntent.Builder {
        val browser = CustomTabsClient.getPackageName(context, null) ?: return builder
        if (CustomTabsClient.isEphemeralBrowsingSupported(context, browser)) {
            builder.setEphemeralBrowsingEnabled(true)
        }
        return builder
    }

    private companion object {
        const val PREFS = "studapp_auth_flags"
        const val KEY = "fresh_sign_in_required"
    }
}
