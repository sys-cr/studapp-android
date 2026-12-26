// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Opens [url] in the user's system-default browser – whichever browser that is.
 *
 * Why the default *standalone* browser (and not an in-app Custom Tab): a Stud.IP
 * web link handed over from the app relies on the browser already holding the
 * Stud.IP web-session cookie – the OAuth login ran in a browser tab that shares
 * its cookie jar with that same browser. Only the user's real default browser
 * can surface that session, so we resolve its package and hand the URL straight
 * to it: no chooser, no in-app tab, and no chance a non-browser app intercepts
 * an https link it verified-app-linked.
 *
 * The bearer/API token never leaves the Keystore and never touches the URL: this
 * carries over only whatever web session the browser itself already holds.
 *
 * Without a browser, or with one the device's administrator blocks, a short
 * message says so.
 */
fun Context.openInDefaultBrowser(url: String) {
    if (!startBrowser(url)) Toast.makeText(this, R.string.browser_unavailable, Toast.LENGTH_LONG).show()
}

private fun Context.startBrowser(url: String): Boolean {
    val uri = Uri.parse(url)
    if (uri.scheme?.lowercase() !in setOf("http", "https")) return false

    val pinned = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    defaultBrowserPackage()?.let { pinned.setPackage(it) }
    if (tryStart(pinned)) return true

    // The pinned default was unavailable (rare) – retry as a plain implicit VIEW,
    // which the system still routes to the default browser.
    return tryStart(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private fun Context.tryStart(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (ignored: ActivityNotFoundException) {
    false
} catch (ignored: SecurityException) {
    false
}

/**
 * Runs one task at a time for a screen: while one is under way, a further tap
 * starts none. A one-time ticket for the website is requested once, and one
 * tab opens.
 */
internal class SingleTask(private val scope: CoroutineScope) {
    private var running: Job? = null

    fun launch(task: suspend () -> Unit) {
        if (running?.isActive == true) return
        running = scope.launch { task() }
    }
}

@Composable
internal fun rememberSingleTask(): SingleTask {
    val scope = rememberCoroutineScope()
    return remember(scope) { SingleTask(scope) }
}

/**
 * Resolves the package of the user's default browser, or null when none is set.
 * Probes a generic host so the result is the *browser*, not an app that
 * verified-app-linked a specific domain. Requires the `<queries>` browser intent
 * in the manifest for package visibility on Android 11+.
 */
private fun Context.defaultBrowserPackage(): String? {
    val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.example.com"))
    val info = packageManager.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY)
    val pkg = info?.activityInfo?.packageName
    // "android" is the resolver/chooser activity → no single default browser set.
    return pkg?.takeUnless { it == "android" || it.isBlank() }
}
