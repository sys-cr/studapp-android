// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.app.Application
import android.content.Intent
import android.net.Uri
import de.studapp2.open.core.auth.InvalidGrantException
import de.studapp2.open.core.auth.IssuerMismatchException
import de.studapp2.open.core.connect.AccessRefusal
import de.studapp2.open.core.connect.AccessRefusedException
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.domain.OrganizationAttestation
import de.studapp2.open.data.auth.attestation.DeviceAttestor
import de.studapp2.open.data.auth.attestation.FakeDeviceKeyProvider
import de.studapp2.open.data.auth.attestation.InMemoryKnownDeviceKeys
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import net.openid.appauth.AuthorizationException
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationResponse
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.ResponseTypeValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The step between the browser sign-in and the token endpoint: an answer that
 * names a foreign issuer, carries no code or reports an error never reaches
 * the token endpoint and stores nothing.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AuthResponseCheckTest {

    private lateinit var storage: TokenStorage
    private lateinit var service: AuthService

    @Before
    fun setup() {
        storage = mockk(relaxed = true)
        service = AuthService(RuntimeEnvironment.getApplication(), storage)
    }

    @Test
    fun `a foreign issuer is refused before the code is exchanged`() = runTest {
        val intent = answer(code = "abc123", issuer = "https://attacker.example.net")

        val error = failureOf { service.handleAuthResponse(ORG, TOKEN_URL, CLIENT_ID, intent) }

        assertTrue(error is IssuerMismatchException)
        coVerify(exactly = 0) { storage.saveSignIn(any(), any()) }
    }

    @Test
    fun `the issuer check runs before the code check`() = runTest {
        val intent = answer(code = null, issuer = "https://attacker.example.net")

        val error = failureOf { service.handleAuthResponse(ORG, TOKEN_URL, CLIENT_ID, intent) }

        assertTrue(error is IssuerMismatchException)
    }

    @Test
    fun `an answer without code ends as an error and stores nothing`() = runTest {
        val intent = answer(code = null, issuer = null)

        val error = failureOf { service.handleAuthResponse(ORG, TOKEN_URL, CLIENT_ID, intent) }

        assertTrue(error is IllegalStateException)
        assertEquals("No authorization code in response", error.message)
        coVerify(exactly = 0) { storage.saveSignIn(any(), any()) }
    }

    @Test
    fun `an intent without an answer is refused`() = runTest {
        val error = failureOf { service.handleAuthResponse(ORG, TOKEN_URL, CLIENT_ID, Intent()) }

        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun `an error answer is passed on as it is`() = runTest {
        val intent = AuthorizationException.AuthorizationRequestErrors.ACCESS_DENIED.toIntent()

        val error = failureOf { service.handleAuthResponse(ORG, TOKEN_URL, CLIENT_ID, intent) }

        assertEquals(AuthorizationException.AuthorizationRequestErrors.ACCESS_DENIED, error)
    }

    @Test
    fun `a rejected grant surfaces as invalid grant`() = runTest {
        val intent = AuthorizationException.TokenRequestErrors.INVALID_GRANT.toIntent()

        val error = failureOf { service.completeAuthorization(organization(), intent) }

        assertTrue(error is InvalidGrantException)
    }

    @Test
    fun `other errors keep their type when the sign-in completes`() = runTest {
        val intent = AuthorizationException.AuthorizationRequestErrors.ACCESS_DENIED.toIntent()

        val error = failureOf { service.completeAuthorization(organization(), intent) }

        assertEquals(AuthorizationException.AuthorizationRequestErrors.ACCESS_DENIED, error)
    }

    @Test
    fun `the code goes to the token endpoint with its verifier and the tokens are kept`() = runTest {
        val calls = mutableListOf<Pair<String, Map<String, String>>>()
        service = serviceAnswering(CodeExchangeResult.Success("a", "r", 42L)) { url, fields -> calls += url to fields }

        assertEquals("a", service.completeAuthorization(organization(), answer(code = "abc123", issuer = null)))

        val (url, fields) = calls.single()
        assertEquals(TOKEN_URL, url)
        assertEquals("authorization_code", fields["grant_type"])
        assertEquals("abc123", fields["code"])
        assertEquals(CLIENT_ID, fields["client_id"])
        assertEquals(REDIRECT_URI, fields["redirect_uri"])
        assertTrue(!fields["code_verifier"].isNullOrEmpty())
        coVerify { storage.saveSignIn(ORG, StoredSignIn("a", "r", 42L, TOKEN_URL, CLIENT_ID, null, deviceKey = null)) }
    }

    @Test
    fun `a refused account is told from a rejected code and stores nothing`() = runTest {
        val intent = answer(code = "abc123", issuer = null)

        service = serviceAnswering(CodeExchangeResult.Refused(AccessRefusal.PRIVILEGED))
        val refused = failureOf { service.completeAuthorization(organization(), intent) }
        assertEquals(AccessRefusal.PRIVILEGED, (refused as AccessRefusedException).refusal)

        service = serviceAnswering(CodeExchangeResult.Rejected("invalid_grant"))
        assertTrue(failureOf { service.completeAuthorization(organization(), intent) } is InvalidGrantException)

        service = serviceAnswering(CodeExchangeResult.Rejected(null))
        assertTrue(failureOf { service.completeAuthorization(organization(), intent) } is AuthorizationException)

        coVerify(exactly = 0) { storage.saveSignIn(any(), any()) }
    }

    @Test
    fun `a sign-in given up on before the code is exchanged leaves no key behind`() = runTest {
        val keys = FakeDeviceKeyProvider()
        val deviceId = CompletableDeferred<String>()
        coEvery { storage.deviceId(ORG) } coAnswers { deviceId.await() }
        service = serviceAnswering(
            CodeExchangeResult.Rejected("invalid_grant"),
            attestor = DeviceAttestor(keys, InMemoryKnownDeviceKeys(), { "q2xsZW5nZQ" }),
        )
        val site = organization().copy(
            oauth2TokenUrl = "https://studip.example.org/jsonapi.php/v1/app-connect/token",
            attestation = OrganizationAttestation(OrganizationAttestation.ENFORCE, "https://studip.example.org/c"),
        )

        val signIn = launch { failureOf { service.completeAuthorization(site, answer("abc123", issuer = null)) } }
        runCurrent()
        signIn.cancel()
        deviceId.complete("device")
        signIn.join()

        assertEquals(emptyList<String>(), keys.aliases(ORG))
    }

    private fun serviceAnswering(
        result: CodeExchangeResult,
        attestor: DeviceAttestor? = null,
        onCall: (String, Map<String, String>) -> Unit = { _, _ -> },
    ) = AuthService(
        context = RuntimeEnvironment.getApplication(),
        tokenStorage = storage,
        codeExchangeCall = { url, fields ->
            onCall(url, fields)
            result
        },
        refreshCall = { _, _, _, _ -> RefreshResult.Transient },
        attestor = attestor,
    )

    private fun answer(code: String?, issuer: String?): Intent {
        val configuration = AuthorizationServiceConfiguration(Uri.parse(AUTHORIZE_URL), Uri.parse(TOKEN_URL))
        val request = AuthorizationRequest.Builder(
            configuration,
            CLIENT_ID,
            ResponseTypeValues.CODE,
            Uri.parse(REDIRECT_URI),
        ).build()
        val response = AuthorizationResponse.Builder(request)
            .setState(request.state)
            .setAuthorizationCode(code)
            .setAdditionalParameters(issuer?.let { mapOf("iss" to it) } ?: emptyMap())
            .build()
        return response.toIntent()
    }

    private fun organization() = Organization(
        id = ORG,
        displayName = "Testhochschule",
        shortTitle = "TEST",
        host = "studip.example.org",
        jsonApiBaseUrl = "https://studip.example.org/jsonapi.php/v1",
        oauth2AuthorizeUrl = AUTHORIZE_URL,
        oauth2TokenUrl = TOKEN_URL,
        oauth2ClientId = CLIENT_ID,
        oauth2RedirectUri = REDIRECT_URI,
        iconUrl = null,
        webHomeUrl = null,
    )

    private suspend fun failureOf(block: suspend () -> Unit): Throwable {
        try {
            block()
        } catch (e: Throwable) {
            return e
        }
        fail("Expected the answer to be refused")
        error("unreachable")
    }

    private companion object {
        const val ORG = "test-org"
        const val CLIENT_ID = "test-client"
        const val AUTHORIZE_URL = "https://studip.example.org/dispatch.php/api/oauth2/authorize"
        const val TOKEN_URL = "https://studip.example.org/dispatch.php/api/oauth2/token"
        const val REDIRECT_URI = "de.studapp2.open:/oauth2/callback"
    }
}
