// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Why the session is being torn down; decides what the user is told afterwards.
 * Ordered from the least to the most specific.
 */
enum class TeardownReason {
    /** Sign-out, including an expired session: only a failure is worth a word. */
    SignOut,

    /**
     * The site refused the session (device removed in Stud.IP, sign-in revoked
     * or run out): the user did not ask, so they are told why they are out.
     */
    DeviceRemoved,

    /** root blocked the person for the app; the web stays usable. */
    AccessBlocked,

    /** The operator keeps admin and root out of the app; the web stays usable. */
    AccessPrivileged,

    /** The site requires the app check and the app sent no proof: update the app. */
    AttestationRequired,

    /** The app or the device could not prove to the site that it is the Stud.App. */
    AttestationInvalid,

    /** The privacy action "delete all local data": the user asked, so they get an answer. */
    EraseAll,
}

/** Reasons whose dialog names the affected site. */
private val SITE_NAMING_REASONS =
    setOf(
        TeardownReason.DeviceRemoved,
        TeardownReason.AccessBlocked,
        TeardownReason.AccessPrivileged,
        TeardownReason.AttestationRequired,
        TeardownReason.AttestationInvalid,
    )

/**
 * How the last teardown ended.
 *
 * @property failedSteps Names of the steps that failed (see [SessionTeardown]);
 *   empty means everything was wiped.
 * @property siteId The site the session belonged to, when the outcome names it.
 */
data class TeardownOutcome(val reason: TeardownReason, val failedSteps: List<String>, val siteId: String? = null)

/**
 * Runs [SessionTeardown] in the application scope.
 *
 * In the settings screen's composition scope, "Delete all data" would be
 * cancelled half-way by the user leaving settings – or by the wipe itself
 * routing to the login screen – and its step results never shown. Here the wipe
 * finishes whatever the UI does, a second request while one runs joins or
 * follows it instead of starting a parallel wipe, and the outcome waits in [outcome]
 * until the UI has shown it.
 */
class TeardownRunner(
    private val teardown: SessionTeardown,
    private val scope: CoroutineScope,
) {
    private val _outcome = MutableStateFlow<TeardownOutcome?>(null)

    /** The result of the last teardown until [acknowledge] is called. */
    val outcome: StateFlow<TeardownOutcome?> = _outcome.asStateFlow()

    private class Run(val orgId: String?, var reason: TeardownReason) {
        lateinit var result: Deferred<List<String>>
    }

    private var running: Run? = null

    /**
     * Starts the teardown for [orgId], or returns the one already running.
     * The returned value lists the failed steps.
     *
     * One ended session can be reported in several ways at once: a request the
     * site refuses, and others that find no token any more. The most specific
     * [TeardownReason] is the one the user is told. Deleting all local data
     * wipes more than any other reason, so it follows a running teardown
     * instead of joining it.
     */
    fun start(orgId: String?, reason: TeardownReason): Deferred<List<String>> = synchronized(this) {
        val eraseAll = reason == TeardownReason.EraseAll
        val current = running?.takeUnless { it.result.isCompleted }
        if (current != null && (!eraseAll || current.reason == TeardownReason.EraseAll)) {
            if (reason > current.reason && orgId == current.orgId) current.reason = reason
            return current.result
        }
        val run = Run(orgId, reason)
        run.result = scope.async {
            current?.result?.join()
            val failed = teardown.run(orgId, eraseAll)
            publish(run, failed)
            failed
        }
        running = run
        run.result
    }

    private fun publish(run: Run, failed: List<String>) = synchronized(this) {
        // These outcomes name the site: the dialog says which one ended.
        _outcome.value = TeardownOutcome(run.reason, failed, run.orgId.takeIf { run.reason in SITE_NAMING_REASONS })
    }

    /** The outcome has been shown. */
    fun acknowledge() {
        _outcome.value = null
    }
}
