// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.login

import android.content.Intent
import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.auth.AuthGateway
import de.studapp2.open.core.auth.InvalidGrantException
import de.studapp2.open.core.connect.AccessRefusal
import de.studapp2.open.core.connect.AccessRefusedException
import de.studapp2.open.core.connect.ConnectLinkParser
import de.studapp2.open.core.connect.ConnectLinkResult
import de.studapp2.open.core.connect.ConnectRequest
import de.studapp2.open.core.connect.DeviceRegistrar
import de.studapp2.open.core.connect.DiscoveryOutcome
import de.studapp2.open.core.connect.InstanceDiscovery
import de.studapp2.open.core.connect.PairingException
import de.studapp2.open.core.connect.PairingFailure
import de.studapp2.open.core.connect.PendingConnectRequests
import de.studapp2.open.core.connect.RegistrationOutcome
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.repository.SessionStateRepository
import de.studapp2.open.core.util.suspendCatching
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.IOException

/** Where the connect screen stands. */
sealed interface ConnectStep {
    /**
     * Address entry; [errorRes] explains why the last attempt did not go on.
     * [unconnectedHost]: the address answered, but not as a site the app can
     * connect to: the user may ask the Stud.App support for the connection.
     */
    data class Address(@StringRes val errorRes: Int? = null, val unconnectedHost: String? = null) : ConnectStep

    /** Reading the discovery of [address] (`host[:port][/base/path]`). */
    data class Discovering(val address: String) : ConnectStep

    /**
     * The instance answered: the user checks name and host before anything
     * else happens. [canPair] – a pairing code is waiting and the site
     * redeems codes.
     */
    data class Confirm(val organization: Organization, val canPair: Boolean) : ConnectStep

    /** Redeeming the code, or registering the device after the browser sign-in. */
    data class Connecting(val organization: Organization) : ConnectStep

    /** The device could not be registered after the browser sign-in; the user may try again. */
    data class RegistrationFailed(val organization: Organization) : ConnectStep

    /**
     * Connected; [accountName] from `users/me` shows whose account this is.
     * [confirmedNotice]: the version of the operator notice confirmed with the
     * pairing code in Stud.IP.
     */
    data class Connected(
        val organization: Organization,
        val accountName: String?,
        val confirmedNotice: String? = null,
    ) : ConnectStep
}

/**
 * Why the last step did not go on, shown in place on the connect screen and
 * gone with the next action. Where the code is spent, the confirmation's
 * primary action is the browser sign-in.
 */
data class ConnectMessage(
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int,
)

/**
 * Drives connecting the app to a Stud.IP instance:
 *
 *  1. an address comes in – typed, scanned, or from a connect link;
 *  2. the instance's discovery is read and validated; the user confirms
 *     name and host (a link or code never connects on its own);
 *  3. either the pairing code is redeemed (no second sign-in), or the user
 *     signs in in the system browser (PKCE), after which the device is
 *     registered with the site;
 *  4. `users/me` names the account; the site is stored and the session
 *     starts.
 *
 * The pairing code lives only in this view model's memory: it is not saved
 * across process death and never logged.
 */
@Suppress("LongParameterList", "TooManyFunctions")
class ConnectViewModel(
    private val discovery: InstanceDiscovery,
    private val authGateway: AuthGateway,
    private val registrar: DeviceRegistrar,
    private val organizations: OrganizationRepository,
    private val sessionRepository: SessionStateRepository,
    private val pendingConnect: PendingConnectRequests,
    private val accountName: suspend (Organization) -> String?,
    private val confirmNotice: suspend (siteId: String, version: String) -> Unit,
    private val debugBuild: Boolean,
    private val savedState: SavedStateHandle = SavedStateHandle(),
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val _step = MutableStateFlow<ConnectStep>(ConnectStep.Address())
    val step: StateFlow<ConnectStep> = _step.asStateFlow()

    private val _address = MutableStateFlow("")
    val address: StateFlow<String> = _address.asStateFlow()

    private val _message = MutableStateFlow<ConnectMessage?>(null)
    val message: StateFlow<ConnectMessage?> = _message.asStateFlow()

    /** The site whose browser sign-in the activity should start. */
    private val _authRequest = MutableStateFlow<Organization?>(null)
    val authRequest: StateFlow<Organization?> = _authRequest.asStateFlow()

    /** The site whose browser sign-in is open; also kept in [savedState] for process death. */
    private val _authorizing = MutableStateFlow<Organization?>(savedOrganization())
    val authorizing: StateFlow<Organization?> = _authorizing.asStateFlow()

    /** A pairing code and the site it was issued for; it is never sent to another one. */
    private class PendingCode(val siteId: String, val value: String)

    /** Pairing code of the site being confirmed. Memory only. */
    private var pendingCode: PendingCode? = null
    private var pendingEtag: String? = null

    /** The discovery in flight. A newer request cancels it, so its answer cannot take the newer one's place. */
    private var discoveryJob: Job? = null

    /** Drops the tokens of a sign-in the person left; a new attempt waits for it. */
    private var discardJob: Job? = null

    init {
        viewModelScope.launch {
            pendingConnect.request.filterNotNull().collect { request ->
                pendingConnect.consume()
                start(request)
            }
        }
        viewModelScope.launch {
            pendingConnect.suggestedHost.filterNotNull().collect { suggestion ->
                pendingConnect.consumeSuggestion()
                _address.value = suggestion.address
            }
        }
    }

    fun updateAddress(value: String) {
        _address.value = value
        if ((_step.value as? ConnectStep.Address)?.errorRes != null) _step.value = ConnectStep.Address()
    }

    /** The user submitted the typed address. */
    fun submitAddress() {
        when (val result = ConnectLinkParser.parseTypedAddress(_address.value, debugBuild)) {
            is ConnectLinkResult.Accepted -> start(result.request)
            is ConnectLinkResult.Rejected -> _step.value = ConnectStep.Address(addressErrorRes(result.reason))
        }
    }

    /** Content of a scanned QR code: a landing page URL or a connect link. */
    fun onScanned(content: String): Boolean {
        val result = ConnectLinkParser.parseScanned(content, debugBuild)
        if (result is ConnectLinkResult.Accepted) start(result.request)
        return result is ConnectLinkResult.Accepted
    }

    /** Reads the discovery of [request]'s host; the code waits for the user's confirmation. */
    fun start(request: ConnectRequest) {
        if (_step.value is ConnectStep.Connecting || _authorizing.value != null) return
        discoveryJob?.cancel()
        dropFailedRegistration()
        pendingCode = null
        _message.value = null
        _address.value = request.address
        _step.value = ConnectStep.Discovering(request.address)
        discoveryJob = viewModelScope.launch {
            // A new sign-in to the same site must not lose its tokens to this.
            discardJob?.join()
            val outcome = discovery.discover(request.withoutCode())
            // A discovery that ignores cancellation still must not show a site the user left.
            ensureActive()
            _step.value = when (outcome) {
                is DiscoveryOutcome.Found -> confirmStep(outcome, request.code)
                else ->
                    ConnectStep.Address(discoveryErrorRes(outcome), request.address.takeIf { offersRequest(outcome) })
            }
        }
    }

    private fun confirmStep(found: DiscoveryOutcome.Found, code: String?): ConnectStep {
        pendingEtag = found.etag
        val org = found.organization
        if (code != null && !org.pairingAvailable) {
            _message.value = ConnectMessage(R.string.connect_pairing_off_title, R.string.connect_pairing_off_body)
        }
        pendingCode = code?.takeIf { org.pairingAvailable }?.let { PendingCode(org.id, it) }
        return ConnectStep.Confirm(org, canPair = pendingCode != null)
    }

    /** Back to the address entry; a waiting code is dropped. */
    fun back() {
        if (_step.value is ConnectStep.Connecting) return
        discoveryJob?.cancel()
        dropFailedRegistration()
        pendingCode = null
        _message.value = null
        _step.value = ConnectStep.Address()
    }

    /** The user confirmed the site: redeem the pairing code. */
    fun connectWithCode() {
        val confirm = _step.value as? ConnectStep.Confirm ?: return
        val org = confirm.organization
        val code = pendingCode?.takeIf { it.siteId == org.id } ?: return
        _message.value = null
        _step.value = ConnectStep.Connecting(org)
        connecting(org) {
            suspendCatching {
                val confirmedNotice = authGateway.redeemPairingCode(org, code.value)
                pendingCode = null
                connected(org, confirmedNotice)
            }.onFailure { failure ->
                if (failure is PairingException && failure.failure in CODE_SPENT) pendingCode = null
                connectFailed(org, failure)
            }
        }
    }

    /**
     * Runs [attempt] on [org]. Stopped from outside, by a sign-out still under
     * way, it leads back to the confirmation instead of connecting for ever.
     */
    private fun connecting(org: Organization, attempt: suspend () -> Unit) {
        viewModelScope.launch { attempt() }.invokeOnCompletion { stopped ->
            if (stopped != null && _step.value is ConnectStep.Connecting) {
                _step.value = ConnectStep.Confirm(org, canPair = false)
            }
        }
    }

    /** Back to the confirmation with the reason; a code that is not spent stays usable. */
    private suspend fun connectFailed(org: Organization, failure: Throwable) {
        if (failure is AccessRefusedException) return accessRefused(org, failure.refusal)
        _step.value = ConnectStep.Confirm(org, canPair = pendingCode != null)
        _message.value = when (failure) {
            is PairingException -> pairingMessage(failure.failure)
            else -> failed(signInErrorRes(failure))
        }
    }

    /**
     * The user confirmed the site: sign in in the system browser. A waiting
     * code stays usable until the browser returns with a result, so leaving
     * the browser leads back to a confirmation whose buttons all work.
     */
    fun signInWithBrowser() {
        val org = when (val step = _step.value) {
            is ConnectStep.Confirm -> step.organization
            else -> return
        }
        _message.value = null
        _authRequest.value = org
    }

    /** The activity launched the browser for [authRequest]. */
    fun authRequestConsumed() {
        setAuthorizing(_authRequest.value)
        _authRequest.value = null
    }

    /** The user left the sign-in overlay before the browser returned. */
    fun cancelAuthorizing() {
        setAuthorizing(null)
    }

    /**
     * The browser returned. A null [resultIntent] is a cancel. Otherwise the
     * code is exchanged at the site's token endpoint and the device registered.
     */
    // UI boundary: any sign-in failure maps to a localized message.
    fun onAuthResult(resultIntent: Intent?) {
        val org = _authorizing.value ?: return
        if (resultIntent == null) {
            setAuthorizing(null)
            return
        }
        pendingCode = null
        connecting(org) {
            suspendCatching {
                authGateway.completeAuthorization(org, resultIntent)
                setAuthorizing(null)
                register(org)
            }.onFailure { failure ->
                setAuthorizing(null)
                connectFailed(org, failure)
            }
        }
    }

    /** Registers the device after the browser sign-in; the main view opens only after it. */
    private suspend fun register(org: Organization) {
        _step.value = ConnectStep.Connecting(org)
        when (registrar.register(org)) {
            RegistrationOutcome.Registered, RegistrationOutcome.AlreadyRegistered -> connected(org)
            RegistrationOutcome.AccessBlocked -> accessRefused(org, AccessRefusal.BLOCKED)
            RegistrationOutcome.AccessPrivileged -> accessRefused(org, AccessRefusal.PRIVILEGED)
            RegistrationOutcome.AttestationRequired -> accessRefused(org, AccessRefusal.ATTESTATION_REQUIRED)
            RegistrationOutcome.Failed -> _step.value = ConnectStep.RegistrationFailed(org)
        }
    }

    /**
     * The site refuses this account's app access: said plainly, without a retry
     * that cannot help. Tokens already received go, and the next browser
     * sign-in asks for the account again, so another one can be used.
     */
    private suspend fun accessRefused(org: Organization, refusal: AccessRefusal) {
        pendingCode = null
        discardSession(org)
        _step.value = ConnectStep.Address()
        _message.value = when (refusal) {
            AccessRefusal.BLOCKED ->
                ConnectMessage(R.string.connect_access_blocked_title, R.string.connect_access_blocked_body)
            AccessRefusal.PRIVILEGED ->
                ConnectMessage(R.string.connect_access_privileged_title, R.string.connect_access_privileged_body)
            AccessRefusal.ATTESTATION_REQUIRED ->
                ConnectMessage(R.string.connect_attestation_required_title, R.string.connect_attestation_required_body)
            AccessRefusal.ATTESTATION_INVALID ->
                ConnectMessage(R.string.connect_attestation_invalid_title, R.string.connect_attestation_invalid_body)
        }
    }

    /** Tries the registration once more. */
    fun retryRegistration() {
        val failed = _step.value as? ConnectStep.RegistrationFailed ?: return
        val org = failed.organization
        connecting(org) {
            suspendCatching { register(org) }.onFailure { _step.value = ConnectStep.RegistrationFailed(org) }
        }
    }

    /** Tokens that cannot be dropped now belong to no session; the next start drops them. */
    private suspend fun discardSession(org: Organization) {
        suspendCatching { authGateway.discardSession(org) }
    }

    /** Another site or the address entry instead of a retry: the sign-in that waited for it ends. */
    private fun dropFailedRegistration() {
        val failed = _step.value as? ConnectStep.RegistrationFailed ?: return
        discardJob = viewModelScope.launch { discardSession(failed.organization) }
    }

    /** Gives up after a failed registration: the tokens are dropped, nothing stays connected. */
    fun abandonRegistration() {
        val failed = _step.value as? ConnectStep.RegistrationFailed ?: return
        viewModelScope.launch {
            discardSession(failed.organization)
            _step.value = ConnectStep.Confirm(failed.organization, canPair = false)
        }
    }

    private suspend fun connected(org: Organization, confirmedNotice: String? = null) {
        organizations.save(org, pendingEtag)
        val name = suspendCatching { accountName(org) }.getOrNull()?.takeIf { it.isNotBlank() }
        _step.value = ConnectStep.Connected(org, name, confirmedNotice)
    }

    /** The user has seen whose account this is: the session starts. */
    fun finish() {
        val connected = _step.value as? ConnectStep.Connected ?: return
        val org = connected.organization
        viewModelScope.launch {
            // Before the session opens the shell, which would ask for the notice.
            // Should storing it fail, the notice is only asked for again.
            connected.confirmedNotice?.let { suspendCatching { confirmNotice(org.id, it) } }
            val seconds = now() / MILLIS_PER_SECOND
            val session = SessionState(
                orgId = org.id,
                loggedInAt = seconds,
                lastForegroundAt = seconds,
                jsonApiBaseUrl = org.jsonApiBaseUrl,
                orgDisplayName = org.displayName,
            )
            _message.value = null
            suspendCatching { sessionRepository.save(session) }
                .onFailure { _message.value = failed(R.string.connect_error_generic) }
        }
    }

    private fun setAuthorizing(org: Organization?) {
        _authorizing.value = org
        savedState[KEY_AUTHORIZING] = org?.let { json.encodeToString(Organization.serializer(), it) }
    }

    /** The site of a browser sign-in in flight, after process death. Public site data only. */
    private fun savedOrganization(): Organization? = savedState.get<String>(KEY_AUTHORIZING)?.let {
        runCatching { json.decodeFromString(Organization.serializer(), it) }.getOrNull()
    }

    @StringRes
    private fun addressErrorRes(reason: ConnectLinkResult.Reason): Int = when (reason) {
        ConnectLinkResult.Reason.HostMissing -> R.string.connect_error_address_empty
        ConnectLinkResult.Reason.Scheme -> R.string.connect_error_address_https
        else -> R.string.connect_error_address_invalid
    }

    @StringRes
    private fun discoveryErrorRes(outcome: DiscoveryOutcome): Int = when (outcome) {
        DiscoveryOutcome.NotEnabled -> R.string.connect_error_not_enabled
        DiscoveryOutcome.UpdateRequired -> R.string.connect_error_update_required
        is DiscoveryOutcome.Invalid -> R.string.connect_error_invalid_discovery
        DiscoveryOutcome.Unreachable -> R.string.connect_error_network
        else -> R.string.connect_error_generic
    }

    /** The site runs no usable app-connect: asking for the connection may help. */
    private fun offersRequest(outcome: DiscoveryOutcome): Boolean =
        outcome == DiscoveryOutcome.NotEnabled || outcome is DiscoveryOutcome.Invalid

    private fun pairingMessage(failure: PairingFailure): ConnectMessage = when (failure) {
        PairingFailure.CodeRejected -> ConnectMessage(
            R.string.connect_code_rejected_title,
            R.string.connect_code_rejected_body,
        )
        PairingFailure.PairingOff -> ConnectMessage(
            R.string.connect_pairing_off_title,
            R.string.connect_pairing_off_body,
        )
        PairingFailure.SlowDown -> failed(R.string.connect_error_slow_down)
        PairingFailure.ClientRejected -> failed(R.string.connect_error_not_enabled)
        PairingFailure.Unreachable -> failed(R.string.connect_error_network)
        PairingFailure.Failed -> failed(R.string.connect_error_generic)
    }

    private fun failed(@StringRes bodyRes: Int) = ConnectMessage(R.string.connect_error_title, bodyRes)

    @StringRes
    private fun signInErrorRes(e: Throwable): Int = when (e) {
        is InvalidGrantException -> R.string.connect_error_sign_in_again
        is IOException -> R.string.connect_error_network
        else -> R.string.connect_error_sign_in_failed
    }

    private companion object {
        const val KEY_AUTHORIZING = "authorizing_site"
        const val MILLIS_PER_SECOND = 1_000L

        /** Failures after which the code is of no further use. */
        val CODE_SPENT = setOf(PairingFailure.CodeRejected, PairingFailure.PairingOff, PairingFailure.ClientRejected)

        val json = Json { ignoreUnknownKeys = true }
    }
}
