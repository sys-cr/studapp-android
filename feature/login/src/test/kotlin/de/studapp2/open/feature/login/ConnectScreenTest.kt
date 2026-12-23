// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.login

import android.app.Application
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import de.studapp2.open.core.auth.AuthGateway
import de.studapp2.open.core.connect.ConnectRequest
import de.studapp2.open.core.connect.DeviceRegistrar
import de.studapp2.open.core.connect.DiscoveryOutcome
import de.studapp2.open.core.connect.InstanceDiscovery
import de.studapp2.open.core.connect.PairingException
import de.studapp2.open.core.connect.PairingFailure
import de.studapp2.open.core.connect.PendingConnectRequests
import de.studapp2.open.core.connect.RegistrationOutcome
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.ui.theme.StudAppTheme
import io.mockk.coEvery
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The connect screen as a user drives it, English resources. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "en")
class ConnectScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val site = Organization(
        id = "studip.example.org",
        displayName = "Universität Musterstadt",
        shortTitle = "UMS",
        host = "studip.example.org",
        jsonApiBaseUrl = "https://studip.example.org/jsonapi.php/v1",
        oauth2AuthorizeUrl = "https://studip.example.org/dispatch.php/api/oauth2/authorize",
        oauth2TokenUrl = "https://studip.example.org/jsonapi.php/v1/app-connect/token",
        oauth2ClientId = "7",
        oauth2RedirectUri = "de.studapp2.open:/oauth2/callback",
        iconUrl = null,
        webHomeUrl = "https://studip.example.org/",
        pairingAvailable = true,
    )
    private var discovery: DiscoveryOutcome = DiscoveryOutcome.Found(site, null)
    private val auth = mockk<AuthGateway>(relaxed = true) {
        coEvery { redeemPairingCode(any(), any()) } returns null
    }
    private var registration = RegistrationOutcome.Failed
    private val pending = PendingConnectRequests()

    private fun viewModel() = ConnectViewModel(
        discovery = object : InstanceDiscovery {
            override suspend fun discover(request: ConnectRequest, knownEtag: String?) = discovery
        },
        authGateway = auth,
        registrar = DeviceRegistrar { registration },
        organizations = mockk(relaxed = true),
        sessionRepository = mockk(relaxed = true),
        pendingConnect = pending,
        accountName = { "Ada Lovelace" },
        confirmNotice = { _, _ -> },
        debugBuild = false,
    )

    private fun show(vm: ConnectViewModel, demo: ((Organization) -> Unit)? = null) = compose.setContent {
        StudAppTheme { ConnectScreen(viewModel = vm, devServer = "localhost:8032", onDemoSession = demo) }
    }

    @Test
    fun typedAddressLeadsToConfirmationAndPairing() {
        val vm = viewModel()
        show(vm)
        compose.onNode(hasSetTextAction()).performTextInput("studip.example.org")
        compose.onNodeWithText("Continue").performClick()
        compose.onNodeWithText("Connect to this university?").assertIsDisplayed()
        compose.onNodeWithText("studip.example.org").assertIsDisplayed()
        compose.onNodeWithText("Other address").performClick()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()

        pending.offer(ConnectRequest("studip.example.org", code = CODE))
        compose.onNodeWithText("Connect").performClick()
        compose.onNodeWithText("Signed in as Ada Lovelace").assertIsDisplayed()
        compose.onNodeWithText("Get started").performClick()
    }

    @Test
    fun expiredCodeOffersTheBrowser() {
        coEvery { auth.redeemPairingCode(any(), any()) } throws PairingException(PairingFailure.CodeRejected)
        val vm = viewModel()
        show(vm)
        pending.offer(ConnectRequest("studip.example.org", code = CODE))
        compose.onNodeWithText("Connect").performClick()
        // Shown in place, as on iOS; the spent code turns the primary action into the browser sign-in.
        compose.onNodeWithText("Code expired or already used").assertIsDisplayed()
        compose.onNodeWithText("Sign in with browser").performClick()
        assertEquals(site, vm.authRequest.value)
        vm.authRequestConsumed()
        compose.onNodeWithText("Signing in …").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
    }

    @Test
    fun failedRegistrationCanBeRetried() {
        val vm = viewModel()
        var demoSite: Organization? = null
        show(vm) { demoSite = it }
        vm.start(ConnectRequest("studip.example.org"))
        compose.onNodeWithText("Demo without sign-in (debug only)").performScrollTo().performClick()
        assertEquals(site, demoSite)
        vm.signInWithBrowser()
        vm.authRequestConsumed()
        vm.onAuthResult(mockk())
        compose.onNodeWithText("Device not registered").assertIsDisplayed()
        registration = RegistrationOutcome.Registered
        compose.onNodeWithText("Try again").performClick()
        compose.onNodeWithText("Connected").assertIsDisplayed()
    }

    @Test
    fun errorsAndTheDevServerShowOnTheAddressStep() {
        discovery = DiscoveryOutcome.NotEnabled
        val vm = viewModel()
        show(vm)
        compose.onNodeWithText("Local development server: localhost:8032").performClick()
        // Loopback is refused outside debug builds.
        compose.onNodeWithText("This is not a valid address. Enter it like studip.example.org or example.org/studip.")
            .assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextReplacement("studip.example.org")
        compose.onNodeWithText("Continue").performClick()
        compose.onNodeWithText(
            "The Stud.App connection is not set up at this address. Please contact your university’s Stud.IP support.",
        ).assertIsDisplayed()
        compose.onNodeWithText("Request the connection").assertExists()
    }

    @Test
    fun scanningExplainsTheCameraBeforeAsking() {
        hasCamera(true)
        show(viewModel())
        compose.onNodeWithText("Scan QR code").performClick()
        compose.onNodeWithText("Camera for the QR code").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithContentDescription("Camera view").assertDoesNotExist()
    }

    @Test
    fun continueWaitsForAnAddress() {
        show(viewModel())
        compose.onNodeWithText("Continue").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("studip.example.org")
        compose.onNodeWithText("Continue").assertIsEnabled()
    }

    @Test
    fun withoutACameraOnlyTheAddressIsOffered() {
        hasCamera(false)
        show(viewModel())
        compose.onNodeWithText("Scan QR code").assertDoesNotExist()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
    }

    private fun hasCamera(present: Boolean) =
        shadowOf(RuntimeEnvironment.getApplication().packageManager)
            .setSystemFeature(PackageManager.FEATURE_CAMERA_ANY, present)

    private companion object {
        const val CODE = "7K2M9QX4T8WZ3RBN6FJ5HCDV0A"
    }
}
