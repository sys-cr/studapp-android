// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.net

import android.security.NetworkSecurityPolicy
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * The one exception to "HTTPS only" for raw connections: plain HTTP to the
 * local test server on the device's loopback (`localhost`, `127.0.0.1`, e.g.
 * a Stud.IP reached through `adb reverse`).
 *
 * Both conditions must hold: the host is loopback, AND the platform network
 * security policy permits cleartext for it. Only the debug build's
 * network-security-config does; the release configuration forbids cleartext
 * everywhere, so release builds stay HTTPS-only. Any other host – including a
 * LAN address – never gets plain HTTP.
 */
public object LoopbackCleartext {
    private val LOOPBACK_HOSTS = setOf("localhost", "127.0.0.1")

    /** True for `localhost` / `127.0.0.1` (case-insensitive). */
    public fun isLoopbackHost(host: String?): Boolean = host != null && host.lowercase() in LOOPBACK_HOSTS

    /**
     * Whether [url] may be fetched over plain HTTP. [platformPermits] asks the
     * network security policy; it is only consulted for a loopback host.
     */
    public fun permits(url: URL, platformPermits: (host: String) -> Boolean = ::platformPermitsCleartext): Boolean =
        url.protocol.equals("http", ignoreCase = true) && isLoopbackHost(url.host) && platformPermits(url.host)
}

/** The platform's network-security-config verdict for cleartext to [host]. */
public fun platformPermitsCleartext(host: String): Boolean =
    NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(host)

/**
 * Opens [url] for a raw request (AppAuth's token endpoint, file downloads):
 * an HTTPS connection with the TLS rule of [tlsFloorSocketFactory], or – only
 * under [LoopbackCleartext] – a plain HTTP connection to the local test
 * server. Returns null for anything else; nothing is connected yet then.
 */
public fun openTransportConnection(
    url: URL,
    platformPermits: (host: String) -> Boolean = ::platformPermitsCleartext,
): HttpURLConnection? = when (val connection = url.openConnection()) {
    is HttpsURLConnection -> connection.apply { sslSocketFactory = tlsFloorSocketFactory }
    is HttpURLConnection -> connection.takeIf { LoopbackCleartext.permits(url, platformPermits) }
    else -> null
}
