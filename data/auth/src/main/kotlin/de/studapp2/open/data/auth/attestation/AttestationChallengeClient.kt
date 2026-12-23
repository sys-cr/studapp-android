// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth.attestation

import de.studapp2.open.data.auth.TokenDocument
import de.studapp2.open.data.auth.TokenEndpoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Fetches a one-time challenge from a site's challenge endpoint (`POST`
 * without a body, `201` with `{"challenge": …}`), over the same transport as
 * the token requests ([TokenEndpoint]: HTTPS, no redirects).
 */
internal class AttestationChallengeClient(private val endpoint: TokenEndpoint) {

    /** The challenge text; throws [IOException] when there is none. */
    suspend fun fetch(url: String): String = withContext(Dispatchers.IO) {
        val answer = endpoint.post(url, "")
        val challenge = TokenDocument.parse(answer.body).text("challenge")
        if (answer.status != HTTP_CREATED || challenge == null || challenge.length > MAX_LENGTH) {
            throw IOException("No attestation challenge (status ${answer.status})")
        }
        challenge
    }

    private companion object {
        const val HTTP_CREATED = 201
        const val MAX_LENGTH = 64
    }
}
