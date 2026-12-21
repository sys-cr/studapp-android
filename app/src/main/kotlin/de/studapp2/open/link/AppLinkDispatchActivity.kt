// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.link

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import de.studapp2.open.BuildConfig
import de.studapp2.open.MainActivity
import de.studapp2.open.core.connect.ConnectLinkParser
import de.studapp2.open.core.connect.ConnectLinkResult
import de.studapp2.open.core.connect.PendingConnectRequests
import net.openid.appauth.RedirectUriReceiverActivity
import org.koin.android.ext.android.inject

/** Where a `de.studapp2.open:` link goes, decided by its path alone. */
internal enum class AppLinkRoute {
    /** `/oauth2/callback` – the OAuth2 redirect, handed to AppAuth unchanged. */
    OAuthCallback,

    /** `/connect` – a connect request for the login screen. */
    Connect,

    /** Anything else – dropped. */
    Unknown,
    ;

    companion object {
        const val OAUTH_CALLBACK_PATH = "/oauth2/callback"

        /** Routes by exact path; a link with an authority (`scheme://…`) is never routed. */
        fun of(scheme: String?, authority: String?, path: String?): AppLinkRoute = when {
            !ConnectLinkParser.SCHEME.equals(scheme, ignoreCase = true) || authority != null -> Unknown
            path == OAUTH_CALLBACK_PATH -> OAuthCallback
            path == ConnectLinkParser.PATH -> Connect
            else -> Unknown
        }
    }
}

/**
 * Owns the app's URL scheme and dispatches by path. Android matches a path in
 * an intent filter only together with a host, and the app's links have none
 * (`de.studapp2.open:/oauth2/callback`), so a single activity claims the
 * scheme and routes in code:
 *
 *  - `/oauth2/callback` is forwarded unchanged to AppAuth's
 *    [RedirectUriReceiverActivity] (not reachable from outside), so the
 *    sign-in completes in AppAuth, in the task that started it.
 *  - `/connect` is validated strictly ([ConnectLinkParser]) and parked in
 *    [PendingConnectRequests]; the login screen shows it and waits for the
 *    user. A link never connects on its own.
 *  - Everything else is dropped. Log lines name the route or rejection reason,
 *    never a part of the link (it may carry an authorization or pairing code).
 */
class AppLinkDispatchActivity : Activity() {

    private val pendingConnect: PendingConnectRequests by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A recreated instance already dispatched its link.
        if (savedInstanceState == null) dispatch(intent)
        finish()
    }

    private fun dispatch(intent: Intent?) {
        val data: Uri? = intent?.data
        if (intent?.action != Intent.ACTION_VIEW || data == null) {
            Log.w(TAG, "Ignored link without a VIEW action or data")
            return
        }
        when (AppLinkRoute.of(data.scheme, data.encodedAuthority, data.encodedPath)) {
            AppLinkRoute.OAuthCallback -> forwardToAppAuth(intent)
            AppLinkRoute.Connect -> offerConnect(data)
            AppLinkRoute.Unknown -> Log.w(TAG, "Ignored link with an unknown path")
        }
    }

    private fun forwardToAppAuth(intent: Intent) {
        val forward = Intent(intent).apply {
            component = ComponentName(this@AppLinkDispatchActivity, RedirectUriReceiverActivity::class.java)
            // Launched from this activity, in its task – as a direct start would be.
            flags = 0
        }
        startActivity(forward)
    }

    private fun offerConnect(data: Uri) {
        // Loopback hosts and ports (local test server) only in debug builds.
        when (val result = ConnectLinkParser.parseConnectLink(data.toString(), debugBuild = BuildConfig.DEBUG)) {
            is ConnectLinkResult.Accepted -> {
                pendingConnect.offer(result.request)
                startActivity(Intent(this, MainActivity::class.java))
            }
            is ConnectLinkResult.Rejected -> Log.w(TAG, "Rejected connect link: ${result.reason}")
        }
    }

    private companion object {
        const val TAG = "AppLinkDispatch"
    }
}
