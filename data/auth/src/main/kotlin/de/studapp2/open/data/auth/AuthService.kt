// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import de.studapp2.open.core.auth.AuthGateway
import de.studapp2.open.core.auth.InvalidGrantException
import de.studapp2.open.core.auth.IssuerMismatchException
import de.studapp2.open.core.connect.AccessRefusal
import de.studapp2.open.core.connect.AccessRefusedException
import de.studapp2.open.core.connect.DeviceIdentity
import de.studapp2.open.core.connect.OauthIssuer
import de.studapp2.open.core.connect.PairingException
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.domain.OrganizationAttestation
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.auth.attestation.AndroidDeviceKeyProvider
import de.studapp2.open.data.auth.attestation.AttestationChallengeClient
import de.studapp2.open.data.auth.attestation.AttestationFields
import de.studapp2.open.data.auth.attestation.DeviceAttestor
import de.studapp2.open.data.net.openTransportConnection
import de.studapp2.open.data.net.platformPermitsCleartext
import de.studapp2.open.data.net.tlsFloorSocketFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import net.openid.appauth.AppAuthConfiguration
import net.openid.appauth.AuthorizationException
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationResponse
import net.openid.appauth.AuthorizationService
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.ResponseTypeValues
import net.openid.appauth.TokenRequest
import net.openid.appauth.connectivity.ConnectionBuilder
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs

private const val TAG = "AuthService"

/** Longest a sign-out waits for the site to confirm the revocation. */
private const val REVOKE_TIMEOUT_MS = 5_000L

/**
 * OAuth2 + PKCE (S256) authentication service backed by AppAuth-Android.
 * Tokens are stored in [TokenStorage] keyed by organisation ID.
 *
 * Public client, PKCE S256 enforced.
 * Tokens stored exclusively in Keystore-sealed preferences ([TokenStorage]).
 * Logout clears all stored tokens locally; where the site's discovery names a
 * revocation endpoint, [revoke] then tells the site.
 * Each organisation has an isolated token store.
 */
class AuthService internal constructor(
    private val context: Context,
    private val tokenStorage: TokenStorage,
    endpoint: TokenEndpoint = TokenEndpoint(),
    private val pairingCall: PairingCall = PairingClient(endpoint)::redeem,
    private val deviceName: () -> String = DeviceName::current,
    private val revokeCall: suspend (url: String, clientId: String, token: String) -> Boolean =
        RevocationClient(endpoint)::revoke,
    private val codeExchangeCall: suspend (tokenUrl: String, fields: Map<String, String>) -> CodeExchangeResult =
        CodeExchangeClient(endpoint)::exchange,
    private val attestor: DeviceAttestor? = null,
    private val organizationOf: suspend (orgId: String) -> Organization? = { null },
    private val refreshCall: RefreshCall,
) : AuthGateway {
    /**
     * [appVersion] is announced to the site's OAuth endpoints; blank leaves it off.
     * [organizationOf] looks a connected site up in its stored discovery: the
     * refresh needs its app check and its revocation endpoint. [clockOffsetOf]
     * tells by how many seconds a site's clock is ahead, if known.
     */
    constructor(
        context: Context,
        tokenStorage: TokenStorage,
        appVersion: String = "",
        organizationOf: suspend (orgId: String) -> Organization? = { null },
        clockOffsetOf: (orgId: String) -> Long? = { null },
    ) : this(
        context,
        tokenStorage,
        endpoint = TokenEndpoint(appVersion),
        refreshCall = RefreshTokenClient(TokenEndpoint(appVersion))::refresh,
        attestor = DeviceAttestor(
            AndroidDeviceKeyProvider(),
            tokenStorage,
            AttestationChallengeClient(TokenEndpoint(appVersion))::fetch,
            clockOffsetOf,
        ),
        organizationOf = organizationOf,
    )

    // Mutex prevents parallel token-refresh races
    private val refreshMutex = Mutex()

    // The refresh last started, under [refreshMutex]. It outlives a caller that
    // goes away, so the next one waits for it.
    private var runningRefresh: Job? = null

    // Orders token writes against sign-out. Separate from [refreshMutex] on
    // purpose: that one is held across the refresh request (up to 45 s), and a
    // sign-out must not wait for the network.
    private val storeMutex = Mutex()

    private val freshSignIn = FreshSignIn(context)

    // Bumped (under [storeMutex]) by every sign-out and every new login. A
    // refresh remembers the value before its request and persists its result
    // only if it is unchanged – otherwise a refresh still in flight at sign-out
    // would write a valid refresh token back after the wipe, or a stale one
    // over the next login.
    @Volatile
    private var sessionGeneration = 0L

    // Persisted until handled: a refresh failing in a background worker, with
    // no screen listening, still reaches the next collector (also after
    // process death), and exactly one of them.
    private val sessionEnds = SessionEndSignals(context)

    /**
     * Emits the orgId once the stored refresh token is definitively dead
     * (invalid_grant) and the tokens were cleared. Without a listener acting on
     * this, the app would keep serving stale cache in a zombie session – the
     * root router collects it and tears the session down to a clean re-login.
     * A signal raised while nobody collects waits for the next collector.
     */
    val sessionExpired: Flow<String> = sessionEnds.expired.signals

    /**
     * Emits the orgId once the site itself refused the refresh token for good
     * (after a `401`): the device was removed on the site's "Stud.App
     * connection" page, the sign-in was revoked, or it ran out. The tokens are
     * cleared already. Unlike [sessionExpired], the user has to be told, and
     * the site's local data goes too. Waits for a collector like [sessionExpired].
     */
    val sessionRevoked: Flow<String> = sessionEnds.revoked.signals

    /**
     * Emits the orgId once root blocked the person for the app
     * (`app-connect-access-blocked`, on a request or a token refresh). Like
     * [sessionRevoked] the user has to be told and the local data goes, but the
     * message says the web stays usable.
     */
    val accessBlocked: Flow<String> = sessionEnds.blocked.signals

    /**
     * Emits the orgId once the operator keeps admin and root out of the app
     * (`app-connect-access-privileged`). Handled like [accessBlocked] with
     * its own message.
     */
    val accessPrivileged: Flow<String> = sessionEnds.privileged.signals

    /**
     * Emits the orgId once the site's app check refused a refresh because it
     * carried no proof (`app_connect_attestation_required`): the session ends,
     * and the person is told to update the app.
     */
    val attestationRequired: Flow<String> = sessionEnds.attestationRequired.signals

    /**
     * Emits the orgId once the site's app check refused the proof of a refresh
     * (`app_connect_attestation_invalid`). Handled like [attestationRequired].
     */
    val attestationInvalid: Flow<String> = sessionEnds.attestationInvalid.signals

    /**
     * Names the session of the moment: another value after every sign-in and
     * sign-out, so a late answer can be told to belong to a session that is over.
     */
    val sessionStamp: Long get() = sessionGeneration

    /**
     * Raised by the JSON:API clients (through the app's wiring) when the site
     * refuses the person's app access. Ignored when the refused request was
     * sent under another [stamp] than the current [sessionStamp].
     */
    suspend fun raiseAccessRefused(orgId: String, refusal: AccessRefusal, stamp: Long) = storeMutex.withLock {
        if (stamp == sessionGeneration) signalAccessRefused(orgId, refusal)
    }

    init {
        // A token store the keystore could not decrypt was recreated empty:
        // the session is gone, so route to a clean re-login instead of letting
        // every request fail unauthenticated.
        tokenStorage.onStoreReset = { orgId -> sessionEnds.expired.raise(orgId) }
    }

    // Single AuthorizationService for the service lifetime – avoids leaking a
    // CustomTabsServiceConnection on every auth/refresh.
    private val authorizationService: AuthorizationService by lazy {
        AuthorizationService(
            context,
            AppAuthConfiguration.Builder().setConnectionBuilder(TlsConnectionBuilder).build(),
        )
    }

    /**
     * Builds an [Intent] that launches the OAuth2 authorisation flow
     * in a Chrome Custom Tab.
     */
    override fun buildAuthIntent(org: Organization): Intent {
        val config = AuthorizationServiceConfiguration(
            Uri.parse(org.oauth2AuthorizeUrl),
            Uri.parse(org.oauth2TokenUrl),
        )
        val request = AuthorizationRequest.Builder(
            config,
            org.oauth2ClientId,
            ResponseTypeValues.CODE,
            Uri.parse(org.oauth2RedirectUri),
        )
            // Stud.IP OAuth2 exposes a single "api" scope (not the OIDC scopes).
            .setScopes(org.oauth2Scopes.ifEmpty { listOf("api") })
            .build()
        // Public client configuration only; never codes, tokens or PKCE values.
        // Debug level: release builds keep warnings and errors only.
        Log.d(
            TAG,
            "authorize start: org=${org.id} client_id=${org.oauth2ClientId} " +
                "redirect_uri=${org.oauth2RedirectUri} host=${config.authorizationEndpoint.host}",
        )

        if (!freshSignIn.isRequired()) return authorizationService.getAuthorizationRequestIntent(request)
        // First sign-in after a sign-out: a private tab without the browser's
        // cookies, so the previous person's Stud.IP / Shibboleth session cannot
        // sign the next one in without asking.
        val tab = freshSignIn.applyTo(authorizationService.createCustomTabsIntentBuilder(request.toUri())).build()
        return authorizationService.getAuthorizationRequestIntent(request, tab)
    }

    /**
     * Logs the step and the OAuth error code of a failed flow (e.g. `invalid_client`).
     * The server's free-text description is left out: it is Stud.IP text, not a code.
     */
    private fun logFailure(step: String, e: AuthorizationException) {
        Log.w(TAG, "$step failed: type=${e.type} code=${e.code} error=${e.error}")
    }

    /**
     * Handles the redirect callback from the Custom Tab.
     * Exchanges the authorisation code for tokens and persists them.
     *
     * @return The access token on success.
     * @throws AuthorizationException on failure.
     * @throws AccessRefusedException when the site refuses the person's app access.
     * @throws IOException when the token endpoint did not answer.
     */
    suspend fun handleAuthResponse(
        orgId: String,
        tokenUrl: String,
        clientId: String,
        intent: Intent,
        org: Organization? = null,
    ): String {
        val authResponse = AuthorizationResponse.fromIntent(intent)
        val authException = AuthorizationException.fromIntent(intent)

        if (authException != null) {
            logFailure("authorize", authException)
            throw authException
        }
        requireNotNull(authResponse) { "No auth response in intent" }
        rejectForeignIssuer(authResponse)
        // AppAuth reports an answer without code (and without error) as a success.
        check(!authResponse.authorizationCode.isNullOrEmpty()) { "No authorization code in response" }

        return finishingSignIn(orgId, org) {
            val device = org?.let { deviceFields(it) }.orEmpty()
            // Made now, after the browser returned: the challenge must not age
            // while the person signs in.
            val proof = org?.let { attestor?.attestationFields(it.id, it.attestation) } ?: AttestationFields.NONE
            val extra = proof.fields + device
            settling(proof, orgId) {
                val tokens = exchangeCode(authResponse.createTokenExchangeRequest(), extra)
                Log.d(TAG, "authorize done: tokens received for org=$orgId")

                keep(
                    StoredSignIn(
                        accessToken = tokens.accessToken,
                        refreshToken = tokens.refreshToken,
                        accessExpiresAtMs = tokens.expiresAtMs,
                        tokenUrl = tokenUrl,
                        clientId = clientId,
                        revocationUrl = org?.oauth2RevocationUrl,
                        deviceKey = proof.newKey,
                    ),
                )
                tokens.accessToken
            }
        }
    }

    /** What names the device to the site; only app-connect's token endpoint takes it. */
    private suspend fun deviceFields(org: Organization): List<Pair<String, String>> {
        if (!org.oauth2TokenUrl.endsWith(APP_CONNECT_TOKEN_PATH)) return emptyList()
        val device = deviceIdentity(org)
        return listOf("device_id" to device.deviceId, "device_name" to device.name, "platform" to device.platform)
    }

    /** Runs the request that carries [proof]; a key it attests goes unless the sign-in was stored with it. */
    private suspend fun <T> settling(proof: AttestationFields, orgId: String, request: suspend () -> T): T = try {
        request()
    } finally {
        attestor?.settle(proof, orgId)
    }

    /**
     * Runs [signIn] to its end even when the caller goes away: an answer cut
     * off half-way would leave a sign-in on the server that nobody knows. Tokens
     * nobody waits for any more are dropped and revoked.
     */
    private suspend fun <T> finishingSignIn(
        orgId: String,
        org: Organization?,
        signIn: suspend SignIn.() -> T,
    ): T {
        val context = currentCoroutineContext()
        val attempt = SignIn(orgId, org, isWanted = { context.isActive })
        val result = withContext(NonCancellable) { attempt.signIn() }
        if (!context.isActive) {
            withContext(NonCancellable) { attempt.discard() }
            context.ensureActive()
        }
        return result
    }

    /** Runs [store], which writes the tokens bound to [key]; the key it replaces goes. */
    private suspend fun keepingDeviceKey(orgId: String, key: String?, store: suspend () -> Unit) {
        if (attestor == null) store() else attestor.keep(orgId, key, store)
    }

    /**
     * One sign-in under way. [isWanted] turns false when its caller goes away;
     * from then on it leaves a session alone that began in the meantime.
     */
    private inner class SignIn(
        private val orgId: String,
        private val org: Organization?,
        private val isWanted: () -> Boolean,
    ) {
        private var generation = sessionGeneration

        /**
         * Stores [signIn] and revokes the refresh token that is not kept: the new
         * one when storing fails or a later sign-in has taken its place, otherwise
         * the one it replaces.
         */
        suspend fun keep(signIn: StoredSignIn) {
            val newToken = signIn.refreshToken
            val unused = suspendCatching {
                storeMutex.withLock {
                    if (generation != sessionGeneration && !isWanted()) return@withLock newToken
                    val replaced = tokenStorage.getRefreshToken(orgId)
                    startSession {
                        keepingDeviceKey(orgId, signIn.deviceKey) { tokenStorage.saveSignIn(orgId, signIn) }
                    }
                    generation = sessionGeneration
                    replaced.takeIf { it != newToken }
                }
            }.onFailure { revoke(org, newToken) }.getOrThrow()
            revoke(org, unused)
        }

        /** Drops and revokes the tokens, unless another sign-in or a sign-out came after them. */
        suspend fun discard() {
            val ended = storeMutex.withLock { if (generation == sessionGeneration) endSession(orgId) else null }
            revoke(ended)
        }
    }

    /**
     * Refuses an answer whose `iss` (RFC 9207) names a server other than the
     * one the authorization request went to, before the code and the PKCE
     * verifier go to the token endpoint. An answer without `iss` passes: Stud.IP
     * does not send it, and the app has no issuer metadata to demand it from.
     */
    private fun rejectForeignIssuer(response: AuthorizationResponse) {
        val authorizeUrl = response.request.configuration.authorizationEndpoint.toString()
        val issuer = response.additionalParameters["iss"]
        if (!OauthIssuer.isForeign(issuer, authorizeUrl)) return
        // Diagnostics only: both values are public endpoint addresses.
        Log.w(TAG, "authorize refused: iss=$issuer does not match authorize endpoint $authorizeUrl")
        throw IssuerMismatchException()
    }

    /**
     * Redeems a pairing code at the site's token endpoint (the plugin's, from
     * the discovery) and stores the tokens like a browser sign-in does. The
     * device id and model name go along so the site lists the device.
     */
    override suspend fun redeemPairingCode(org: Organization, code: String): String? =
        finishingSignIn(org.id, org) { redeem(org, code) }

    private suspend fun SignIn.redeem(org: Organization, code: String): String? {
        val device = deviceIdentity(org)
        val proof = attestor?.attestationFields(org.id, org.attestation) ?: AttestationFields.NONE
        return settling(proof, org.id) { redeem(org, code, device, proof) }
    }

    private suspend fun SignIn.redeem(
        org: Organization,
        code: String,
        device: DeviceIdentity,
        proof: AttestationFields,
    ): String? =
        when (val result = pairingCall(org.oauth2TokenUrl, org.oauth2ClientId, code, device, proof.fields)) {
            is PairingResult.Success -> {
                keep(
                    StoredSignIn(
                        accessToken = result.accessToken,
                        refreshToken = result.refreshToken,
                        accessExpiresAtMs = result.expiresAtMs,
                        tokenUrl = org.oauth2TokenUrl,
                        clientId = org.oauth2ClientId,
                        revocationUrl = org.oauth2RevocationUrl,
                        deviceKey = proof.newKey,
                    ),
                )
                result.confirmedNotice
            }
            is PairingResult.Failure -> {
                // Diagnostics only – the reason names no part of the code.
                Log.w(TAG, "pairing rejected: ${result.failure}")
                throw PairingException(result.failure)
            }
            is PairingResult.Refused -> {
                Log.w(TAG, "pairing refused: ${result.refusal}")
                throw AccessRefusedException(result.refusal)
            }
        }

    override suspend fun deviceIdentity(org: Organization): DeviceIdentity =
        DeviceIdentity(deviceId = tokenStorage.deviceId(org.id), name = deviceName())

    override suspend fun discardSession(org: Organization) = withContext(NonCancellable) {
        revoke(clearSession(org.id))
        Unit
    }

    /**
     * Runs [save], the writes of a fresh login, as the start of a new session
     * generation. Not cancellable once it runs: the store and the generation
     * have to change together.
     */
    internal suspend fun storeNewSession(save: suspend () -> Unit) = storeMutex.withLock { startSession(save) }

    /** Call under [storeMutex]. */
    private suspend fun startSession(save: suspend () -> Unit) = withContext(NonCancellable) {
        sessionGeneration++
        save()
        freshSignIn.clear()
        // An end signalled for the previous session must not end this one.
        sessionEnds.discardAll()
    }

    /**
     * Returns a valid access token, refreshing transparently when the stored
     * token is missing or expired (60 s skew). Thread-safe via [refreshMutex].
     */
    suspend fun getValidToken(orgId: String, tokenUrl: String, clientId: String): String? {
        if (tokenStorage.hasValidAccessToken(orgId)) {
            return tokenStorage.getAccessToken(orgId)
        }

        return refreshing {
            // Re-check inside lock in case another coroutine already refreshed.
            if (tokenStorage.hasValidAccessToken(orgId)) {
                tokenStorage.getAccessToken(orgId)
            } else {
                val refresh = tokenStorage.getRefreshToken(orgId) ?: return@refreshing null
                refreshToken(orgId, tokenUrl, clientId, refresh)
            }
        }
    }

    /** One refresh at a time; [block] also waits for one whose caller went away. */
    private suspend fun refreshing(block: suspend () -> String?): String? = refreshMutex.withLock {
        runningRefresh?.join()
        block()
    }

    /**
     * Clears all tokens for [orgId] from local storage and returns what [revoke]
     * needs to end them on the server as well. Ends the session generation, so
     * a refresh still in flight cannot write its tokens back.
     */
    suspend fun clearSession(orgId: String): EndedSession? = storeMutex.withLock { endSession(orgId) }

    /**
     * Drops and revokes the tokens of a sign-in the app was quit in before its
     * session was stored. Only for a start without a session, where no tokens
     * belong to anybody; does nothing once this process signed in or out.
     */
    suspend fun discardUnfinishedSignIns() = withContext(NonCancellable) {
        val leftovers = storeMutex.withLock {
            if (sessionGeneration != 0L) return@withLock emptyList()
            tokenStorage.signedInOrgIds().map { endSession(it) }
        }
        leftovers.forEach { revoke(it) }
    }

    /** Call under [storeMutex]. */
    private suspend fun endSession(orgId: String): EndedSession? {
        sessionGeneration++
        // Tokens that cannot be read cannot be revoked; they are deleted all the same.
        val ended = suspendCatching {
            EndedSession(
                orgId = orgId,
                revocationUrl = tokenStorage.getRevocationUrl(orgId),
                clientId = tokenStorage.getClientId(orgId),
                refreshToken = tokenStorage.getRefreshToken(orgId),
            )
        }.getOrNull()
        freshSignIn.require()
        tokenStorage.clearTokens(orgId)
        // Connecting again attests a new key; none outlives the connection.
        attestor?.forget(orgId)
        sessionEnds.discardAll()
        return ended
    }

    /**
     * Best effort after a sign-out: revokes the refresh token at the site's
     * RFC 7009 endpoint, when its discovery names one, so the grant ends on the
     * server too. Bounded by [REVOKE_TIMEOUT_MS]; an error, a refusal or no
     * answer changes nothing. Returns whether the site confirmed it.
     */
    suspend fun revoke(session: EndedSession?): Boolean {
        session ?: return false
        val url = session.revocationUrl ?: storedOrganization(session.orgId)?.oauth2RevocationUrl
        return revoke(url, session.clientId, session.refreshToken)
    }

    private suspend fun storedOrganization(orgId: String): Organization? =
        suspendCatching { organizationOf(orgId) }.getOrNull()

    private suspend fun revoke(org: Organization?, token: String?): Boolean =
        revoke(org?.oauth2RevocationUrl, org?.oauth2ClientId, token)

    private suspend fun revoke(url: String?, clientId: String?, token: String?): Boolean {
        if (url == null || clientId == null || token == null) return false
        return withTimeoutOrNull(REVOKE_TIMEOUT_MS) {
            suspendCatching { revokeCall(url, clientId, token) }.getOrDefault(false)
        } == true
    }

    /**
     * Deletes the tokens of [orgId] and of every other org on the device; null
     * when the session does not say which one is signed in. Returns the ended
     * sessions for [revoke].
     */
    suspend fun clearAllSessions(orgId: String? = null): List<EndedSession> = storeMutex.withLock {
        sessionGeneration++
        freshSignIn.require()
        val stored = suspendCatching { tokenStorage.signedInOrgIds() }.getOrDefault(emptyList())
        val ended = (stored + listOfNotNull(orgId)).distinct().mapNotNull { endSession(it) }
        tokenStorage.clearAll()
        sessionEnds.discardAll()
        ended
    }

    /**
     * Convenience over [handleAuthResponse] – completes the flow for an
     * [Organization] given the Custom Tab result intent. Returns the access token.
     * A rejected grant surfaces as [InvalidGrantException].
     */
    override suspend fun completeAuthorization(org: Organization, resultIntent: Intent): String = try {
        handleAuthResponse(org.id, org.oauth2TokenUrl, org.oauth2ClientId, resultIntent, org)
    } catch (e: AuthorizationException) {
        throw if (isInvalidGrant(e.type, e.code)) InvalidGrantException(e) else e
    }

    /**
     * Returns a valid access token for [orgId] using the OAuth config persisted at
     * login, refreshing transparently when the stored token has expired. This is the
     * token source for [JsonApiClient]: it guarantees requests never go out with a
     * stale token after the app has been idle past the access-token lifetime.
     *
     * Falls back to the raw stored token when no refresh is possible; the server
     * then decides about it.
     */
    suspend fun getValidToken(orgId: String): String? {
        val tokenUrl = tokenStorage.getTokenUrl(orgId)
        val clientId = tokenStorage.getClientId(orgId)
        return if (tokenUrl != null && clientId != null) {
            getValidToken(orgId, tokenUrl, clientId) ?: tokenStorage.getAccessToken(orgId)
        } else {
            tokenStorage.getAccessToken(orgId)
        }
    }

    /**
     * Forces a token refresh regardless of the cached expiry, using the OAuth
     * config persisted at login. Used to recover from a server-side 401 (token
     * revoked before its advertised expiry). Returns the new access token, or null
     * if no refresh is possible (caller should then surface a re-login).
     */
    suspend fun forceRefresh(orgId: String): String? {
        // forceRefresh only runs after a server-side 401 – when no refresh is
        // possible at all (config or refresh token gone), the session is
        // unrecoverable: signal expiry instead of leaving a zombie session.
        val tokenUrl = tokenStorage.getTokenUrl(orgId)
        val clientId = tokenStorage.getClientId(orgId)
        if (tokenUrl == null || clientId == null) {
            sessionEnds.expired.raise(orgId)
            return null
        }
        // The token the server just rejected. Several requests failing at once
        // all land here; the first one refreshes, the others find a different
        // access token once they get the lock and use it instead of rotating
        // the refresh token again for each of them.
        val rejected = tokenStorage.getAccessToken(orgId)
        return refreshing {
            val current = tokenStorage.getAccessToken(orgId)
            if (current != null && current != rejected && tokenStorage.hasValidAccessToken(orgId)) {
                return@refreshing current
            }
            val refresh = tokenStorage.getRefreshToken(orgId)
            if (refresh == null) {
                sessionEnds.expired.raise(orgId)
                return@refreshing null
            }
            refreshToken(orgId, tokenUrl, clientId, refresh)
        }
    }

    // ── Private helpers ──────────────────────────────────────────────────────

    private suspend fun exchangeCode(
        request: TokenRequest,
        extra: List<Pair<String, String>> = emptyList(),
    ): CodeExchangeResult.Success {
        val fields = request.requestParameters + ("client_id" to request.clientId) + extra
        return when (val result = codeExchangeCall(request.configuration.tokenEndpoint.toString(), fields)) {
            is CodeExchangeResult.Success -> result
            is CodeExchangeResult.Refused -> {
                Log.w(TAG, "token refused: ${result.refusal}")
                throw AccessRefusedException(result.refusal)
            }
            is CodeExchangeResult.Rejected -> {
                val template = AuthorizationException.TokenRequestErrors.byString(result.error.orEmpty())
                val failure = AuthorizationException.fromOAuthTemplate(template, result.error, null, null)
                logFailure("token", failure)
                throw failure
            }
        }
    }

    private fun signalAccessRefused(orgId: String, refusal: AccessRefusal) = when (refusal) {
        AccessRefusal.BLOCKED -> sessionEnds.blocked.raise(orgId)
        AccessRefusal.PRIVILEGED -> sessionEnds.privileged.raise(orgId)
        AccessRefusal.ATTESTATION_REQUIRED -> sessionEnds.attestationRequired.raise(orgId)
        AccessRefusal.ATTESTATION_INVALID -> sessionEnds.attestationInvalid.raise(orgId)
    }

    /**
     * Exchanges [refreshToken] and stores the answer. A caller that goes away
     * does not interrupt it: the site rotates the refresh token with the
     * request, so an answer that is not stored leaves only a dead token behind.
     * Nor does the caller wait for it then, so a sign-out can stop the caller at
     * once. The timeouts of [TlsConnectionBuilder] bound how long it takes.
     */
    private suspend fun refreshToken(
        orgId: String,
        tokenUrl: String,
        clientId: String,
        refreshToken: String,
    ): String? {
        val outliving = CoroutineScope(currentCoroutineContext() + Job())
        val refresh = outliving.async { exchangeRefreshToken(orgId, tokenUrl, clientId, refreshToken) }
        runningRefresh = refresh
        return refresh.await()
    }

    private suspend fun exchangeRefreshToken(
        orgId: String,
        tokenUrl: String,
        clientId: String,
        refreshToken: String,
    ): String? {
        val generation = storeMutex.withLock {
            // Signed out since the token was read.
            if (tokenStorage.getRefreshToken(orgId) != refreshToken) return null
            sessionGeneration
        }
        // The site's proof of the device: a signature with its key, or a key
        // added under `observe`.
        val org = storedOrganization(orgId)
        val revocationUrl = tokenStorage.getRevocationUrl(orgId) ?: org?.oauth2RevocationUrl
        val grant = RefreshGrant(orgId, tokenUrl, clientId, refreshToken, org?.attestation)
        // No signature for now: like without a network, a later refresh may work.
        val proof = grant.proof() ?: return null
        return settling(proof, orgId) {
            val result = grant.send(proof)
            // The generation check and the write share [storeMutex] with sign-out, so
            // a result is either stored before the wipe or dropped after it.
            var outdated = false
            val accessToken = storeMutex.withLock {
                // Signed out or signed in anew meanwhile: the answer belongs to
                // a session that no longer exists – neither store nor expire it.
                outdated = generation != sessionGeneration
                if (outdated) null else applyRefresh(orgId, refreshToken, result, proof)
            }
            // The sign-out only knew the token this answer replaced.
            if (outdated && result is RefreshResult.Success) revoke(revocationUrl, clientId, result.refreshToken)
            accessToken
        }
    }

    /** One use of [refreshToken] at the site, with the proof its app check asks for. */
    private inner class RefreshGrant(
        private val orgId: String,
        private val tokenUrl: String,
        private val clientId: String,
        private val refreshToken: String,
        private val attestation: OrganizationAttestation?,
    ) {
        suspend fun proof(clockOffset: Long = attestor?.clockOffset(orgId) ?: 0): AttestationFields? {
            val attestor = attestor ?: return AttestationFields.NONE
            return attestor.refreshFields(orgId, clientId, refreshToken, attestation, clockOffset)
        }

        /**
         * Sends the grant; once more, signed with the server's time, when the
         * clock may be why the site refused the proof. It keeps the refresh token then.
         */
        suspend fun send(proof: AttestationFields): RefreshResult {
            val first = request(proof)
            val clockOffset = first.offsetToRetryWith(attestor?.clockOffset(orgId) ?: 0) ?: return first
            return proof(clockOffset)?.let { request(it) } ?: RefreshResult.Transient
        }

        private suspend fun request(proof: AttestationFields) =
            refreshCall(tokenUrl, clientId, refreshToken, proof.fields)
    }

    /** Stores the answer to a refresh of the current session, or ends the session it refused. */
    private suspend fun applyRefresh(
        orgId: String,
        refreshToken: String,
        result: RefreshResult,
        proof: AttestationFields,
    ): String? =
        when (result) {
            is RefreshResult.Success -> {
                val next = result.refreshToken ?: refreshToken
                val save = suspend {
                    tokenStorage.saveTokens(orgId, result.accessToken, next, result.expiresAtMs, proof.newKey)
                }
                if (proof.newKey == null) save() else keepingDeviceKey(orgId, proof.newKey, save)
                result.accessToken
            }
            is RefreshResult.Dead -> {
                // Diagnostics only – the status carries no PII or token material.
                Log.w(TAG, "token refresh rejected: status=${result.status} refusal=${result.refusal}")
                // A dead refresh token → clear so the app forces a clean re-login
                // instead of looping on it.
                tokenStorage.clearTokens(orgId)
                // One signal only, so the notice names the actual reason.
                result.refusal?.let { signalAccessRefused(orgId, it) } ?: sessionEnds.revoked.raise(orgId)
                null
            }
            // Network error, outage page, unexpected answer: keep the tokens,
            // the caller can retry.
            RefreshResult.Transient -> null
        }
}

/** What is left of a signed-out session: enough to revoke it at the site. */
class EndedSession internal constructor(
    internal val orgId: String,
    internal val revocationUrl: String?,
    internal val clientId: String?,
    internal val refreshToken: String?,
)

/** The pairing grant request, replaceable in tests; [extra] are the fields of the app's attestation. */
internal typealias PairingCall = suspend (
    tokenUrl: String,
    clientId: String,
    code: String,
    device: DeviceIdentity,
    extra: List<Pair<String, String>>,
) -> PairingResult

/** The refresh grant request, replaceable in tests; [extra] are the fields of the device's proof. */
internal typealias RefreshCall = suspend (
    tokenUrl: String,
    clientId: String,
    refreshToken: String,
    extra: List<Pair<String, String>>,
) -> RefreshResult

/** The server's clock offset when a proof signed with [used] was refused and they differ enough to be the reason. */
private fun RefreshResult.offsetToRetryWith(used: Long): Long? =
    (this as? RefreshResult.Dead)?.clockOffset?.takeIf { abs(it - used) > CLOCK_TOLERANCE_S }

/** Well below the 300 seconds a site allows the time of a proof to be off. */
private const val CLOCK_TOLERANCE_S = 60L

/** Path of app-connect's token endpoint, which takes the device fields at the code exchange. */
private const val APP_CONNECT_TOKEN_PATH = "/jsonapi.php/v1/app-connect/token"

/**
 * Opens AppAuth's token-endpoint connections with the TLS rule of
 * [tlsFloorSocketFactory] (TLS 1.3 preferred, TLS 1.2 minimum). HTTPS only –
 * except plain HTTP to the local test server on loopback where the platform
 * policy permits it, i.e. in debug builds ([openTransportConnection]).
 * Redirects are not followed so a token request never leaves the configured host.
 */
internal object TlsConnectionBuilder : ConnectionBuilder {
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000

    override fun openConnection(uri: Uri): HttpURLConnection = openConnection(URL(uri.toString()))

    /** [openConnection] on a plain [URL], with the platform policy injectable for tests. */
    internal fun openConnection(
        url: URL,
        platformPermits: (host: String) -> Boolean = ::platformPermitsCleartext,
    ): HttpURLConnection {
        val connection = openTransportConnection(url, platformPermits)
            ?: throw IOException("Only https connections are permitted")
        return connection.apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = false
        }
    }
}
