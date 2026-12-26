// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.connect.PendingConnectRequests
import de.studapp2.open.core.connect.SiteIds
import de.studapp2.open.core.domain.DisclaimerGate
import de.studapp2.open.core.domain.PendingDisclaimer
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.domain.SupportEmailSanitizer
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.repository.SessionStateRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.auth.AuthService
import de.studapp2.open.data.jsonapi.JsonApiServerProblem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Top-level routing state: are we showing the login flow or the main shell? */
sealed interface AppRoute {
    data object Loading : AppRoute
    data object LoggedOut : AppRoute
    data class LoggedIn(val session: SessionState) : AppRoute

    /** The local database does not open; only deleting the local data helps. */
    data class StoreUnavailable(val phase: StoreRecoveryPhase) : AppRoute
}

/** A failed app call to show, and where the person can report it (`null` = the site names no address). */
data class ServerProblemNotice(val problem: JsonApiServerProblem, val supportAddress: String?)

/** Progress of the recovery from an unreadable local database. */
enum class StoreRecoveryPhase { Idle, Recovering, Failed }

/**
 * Owns the top-level route. Reads the persisted [SessionState]; if present the
 * app opens directly into the main shell, otherwise the login flow. Mirrors the
 * iOS RootView router.
 */
class RootViewModel(
    private val sessionRepository: SessionStateRepository,
    private val authService: AuthService,
    private val teardown: TeardownRunner,
    private val organizations: OrganizationRepository,
    private val appPreferences: AppPreferences,
    private val pendingConnect: PendingConnectRequests = PendingConnectRequests(),
    private val storeHealth: LocalStoreHealth? = null,
    private val serverProblems: ServerProblemReporter = ServerProblemReporter(),
) : ViewModel() {

    /** Null while the database is fine; otherwise how far the recovery got. */
    private val storeRecovery = MutableStateFlow<StoreRecoveryPhase?>(null)

    /** Whether the database is known to open or not; no screen may read it before. */
    private val storeChecked = MutableStateFlow(storeHealth == null)

    /** False until the start knows of no lost or retired session whose data is still being wiped. */
    private val leftoversGone = MutableStateFlow(false)

    val route: StateFlow<AppRoute> = combine(
        sessionRepository.observeSession(),
        storeRecovery,
        storeChecked,
        leftoversGone,
    ) { session, recovery, checked, clean ->
        when {
            !checked -> AppRoute.Loading
            recovery != null -> AppRoute.StoreUnavailable(recovery)
            session != null && !session.isLegacy() -> AppRoute.LoggedIn(session)
            // The wipe would take a sign-in started meanwhile with it. A session
            // of an older app version is retired at start (see init); it never
            // opens the shell.
            else -> if (clean) AppRoute.LoggedOut else AppRoute.Loading
        }
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppRoute.Loading)

    init {
        viewModelScope.launch {
            if (storeHealth?.isReadable() == false) storeRecovery.value = StoreRecoveryPhase.Idle
            storeChecked.value = true
        }
        // A session that can no longer be used (store unreadable, no refresh
        // possible) would otherwise leave a zombie session serving stale cache
        // while every network call 401s. Tear down like a logout → clean re-login.
        viewModelScope.launch {
            authService.sessionExpired.collect { logout() }
        }
        // The site refused the refresh after a 401: the device was removed in
        // Stud.IP (or the sign-in revoked or run out). Its data goes, the user
        // is told, and the connect screen offers the same host again.
        viewModelScope.launch {
            authService.sessionRevoked.collect { siteId ->
                SiteIds.toRequest(siteId)?.let(pendingConnect::suggest)
                teardown.start(siteId, TeardownReason.DeviceRemoved)
            }
        }
        // The plugin refused the person's app access outright: root blocked
        // them, or the operator keeps admin and root out. End the session and
        // tell them, with a message that says Stud.IP in the browser stays usable.
        viewModelScope.launch {
            authService.accessBlocked.collect { accessRefused(it, TeardownReason.AccessBlocked) }
        }
        viewModelScope.launch {
            authService.accessPrivileged.collect { accessRefused(it, TeardownReason.AccessPrivileged) }
        }
        // The site's app check refused the refresh: the app is too old, or it
        // or the device could not prove to be the Stud.App.
        viewModelScope.launch {
            authService.attestationRequired.collect { accessRefused(it, TeardownReason.AttestationRequired) }
        }
        viewModelScope.launch {
            authService.attestationInvalid.collect { accessRefused(it, TeardownReason.AttestationInvalid) }
        }
        viewModelScope.launch {
            // A session that cannot be read is not a missing one: its tokens stay.
            val session = suspendCatching { sessionRepository.currentSession() }.getOrElse {
                leftoversGone.value = true
                return@launch
            }
            suspendCatching {
                when {
                    session == null -> wipeLostSession()
                    session.isLegacy() -> retire(session)
                }
            }
            leftoversGone.value = true
            when {
                // Quit in the middle of a sign-in.
                session == null -> suspendCatching { authService.discardUnfinishedSignIns() }
                session.isLegacy() -> Unit
                // Once per start: the connected site's discovery, in the
                // background (If-None-Match; a failure keeps the stored snapshot).
                else -> suspendCatching { organizations.refreshOrganizations() }
            }
        }
    }

    /**
     * Ends the session of [siteId]. Without one, or with another site signed in,
     * there is nothing to end: a refusal while connecting is shown by the
     * connect screen, a late one of an earlier site is over.
     */
    private suspend fun accessRefused(siteId: String, reason: TeardownReason) {
        val current = suspendCatching { sessionRepository.currentSession() }.getOrNull()
        if (current?.orgId != siteId) return
        SiteIds.toRequest(siteId)?.let(pendingConnect::suggest)
        teardown.start(siteId, reason)
    }

    /** A session lost with its damaged file: which site it belonged to is not known, so all goes. */
    private suspend fun wipeLostSession() {
        if (sessionRepository.wasDamaged()) teardown.start(orgId = null, TeardownReason.SignOut).join()
    }

    /**
     * A session not set up through site discovery: its id is a fixed site
     * name, not the host. Its tokens (under that id) and data are wiped, and
     * the connect screen offers its host, so the user confirms the site and
     * connects anew.
     */
    private suspend fun retire(session: SessionState) {
        SiteIds.fromUrl(session.jsonApiBaseUrl)?.let(SiteIds::toRequest)?.let(pendingConnect::suggest)
        teardown.start(session.orgId, TeardownReason.SignOut).join()
    }

    /** Site and version of a confirmed notice that could not be stored; it stays closed until the app ends. */
    private val unstoredConfirmation = MutableStateFlow<Pair<String, String>?>(null)

    /**
     * The operator notice to show once after connecting, or `null`. Tracks the
     * signed-in site's snapshot and the locally confirmed version, so a changed
     * notice re-appears and a background org refresh is reflected without a
     * re-login. Cleared by [confirmDisclaimer].
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val pendingDisclaimer: StateFlow<PendingDisclaimer?> = route
        .flatMapLatest { current ->
            if (current is AppRoute.LoggedIn) disclaimerFlow(current.session.orgId) else flowOf(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun disclaimerFlow(orgId: String) = combine(
        organizations.getOrganizations().map { orgs -> orgs.firstOrNull { it.id == orgId } },
        appPreferences.confirmedDisclaimerVersion(orgId),
        unstoredConfirmation,
    ) { organization, confirmedVersion, unstored ->
        organization?.let { DisclaimerGate.pending(it, confirmedVersion) }
            ?.takeUnless { it.orgId to it.version == unstored }
    }

    /**
     * Stores the shown notice as confirmed for the current site, which clears
     * the blocking dialog; it returns only when the operator changes the text.
     */
    fun confirmDisclaimer() {
        val pending = pendingDisclaimer.value ?: return
        viewModelScope.launch {
            suspendCatching { appPreferences.setConfirmedDisclaimerVersion(pending.orgId, pending.version) }
                .onFailure { unstoredConfirmation.value = pending.orgId to pending.version }
        }
    }

    /** The last teardown's result, for the root to show; see [acknowledgeTeardown]. */
    val teardownOutcome: StateFlow<TeardownOutcome?> = teardown.outcome

    /**
     * A failed app call worth reporting, for the root to show as a plain
     * dialog, or `null`. Not session-ending; see [dismissServerProblem].
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val serverProblem: StateFlow<ServerProblemNotice?> = serverProblems.current
        .mapLatest { problem -> problem?.let { ServerProblemNotice(it, supportAddress()) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The support address the signed-in institution publishes, if it is a plain one. */
    private suspend fun supportAddress(): String? = suspendCatching {
        val siteId = sessionRepository.currentSession()?.orgId ?: return@suspendCatching null
        SupportEmailSanitizer.sanitized(organizations.getOrganizationById(siteId)?.supportEmail)
    }.getOrNull()

    /** The reportable-problem dialog has been dismissed. */
    fun dismissServerProblem() = serverProblems.dismiss()

    /**
     * Deletes all local data, the unreadable database included, then [restart]s
     * the process so a fresh database is created and the app opens at sign-in.
     */
    fun recoverStore(restart: () -> Unit) {
        val health = storeHealth ?: return
        storeRecovery.value = StoreRecoveryPhase.Recovering
        viewModelScope.launch {
            val orgId = suspendCatching { sessionRepository.currentSession() }.getOrNull()?.orgId
            // Steps that need the database fail; tokens, preferences and files still go.
            suspendCatching { teardown.start(orgId, TeardownReason.EraseAll).await() }
            if (health.reset()) restart() else storeRecovery.value = StoreRecoveryPhase.Failed
        }
    }

    /**
     * Full sign-out: delegates to the shared teardown, so logout and the privacy
     * erase action wipe exactly the same state. The wipe itself runs in the
     * application scope, so it finishes even if this screen goes away.
     */
    fun logout() {
        viewModelScope.launch {
            // Read the session directly (not via `route`, which only has a value
            // while the UI is collecting) so the token wipe is always correct.
            val orgId = suspendCatching { sessionRepository.currentSession() }.getOrNull()?.orgId
            teardown.start(orgId, TeardownReason.SignOut)
        }
    }

    /** The teardown result has been shown. */
    fun acknowledgeTeardown() = teardown.acknowledge()
}

/**
 * True for a session whose id does not name the host of its JSON:API URL –
 * written by an older app version. A base path in the id (`example.org/studip`)
 * is not compared: the discovery already holds the site's addresses below it.
 */
internal fun SessionState.isLegacy(): Boolean = SiteIds.fromUrl(jsonApiBaseUrl) != SiteIds.toRequest(orgId)?.authority
