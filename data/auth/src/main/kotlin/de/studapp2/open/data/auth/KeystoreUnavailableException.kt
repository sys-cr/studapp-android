// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.security.KeyStoreException
import de.studapp2.open.data.auth.attestation.meansKeyGone
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.ProviderException
import javax.crypto.AEADBadTagException

/**
 * The Keystore does not answer right now; what it sealed is intact and a later
 * attempt may open it. An [IOException], so a request that needs a token fails
 * like one without a network.
 */
class KeystoreUnavailableException(cause: Exception) : IOException("keystore unavailable", cause)

/**
 * Whether no later attempt can open the sealed content either: its key is gone
 * or it was not sealed with it. Any other failure is the Keystore's own. It
 * names its cause; a bare [java.security.InvalidKeyException] means no key.
 */
internal fun Exception.meansContentLost(): Boolean {
    if (this is AEADBadTagException) return true
    if (this is GeneralSecurityException && meansKeyGone()) return true
    return when (val reason = cause) {
        null -> !isKeystoreFailure()
        is KeyStoreException -> reason.meansKeyGone()
        is Exception -> reason.meansContentLost()
        else -> false
    }
}

private fun Exception.isKeystoreFailure(): Boolean = this is ProviderException ||
    this is java.security.KeyStoreException ||
    this is IllegalStateException
