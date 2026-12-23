// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.snapshots

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.feature.login.ConnectActions
import de.studapp2.open.feature.login.ConnectContent
import de.studapp2.open.feature.login.ConnectMessage
import de.studapp2.open.feature.login.ConnectStep
import de.studapp2.open.feature.login.ConnectUiState
import de.studapp2.open.feature.login.QrScannerLayout
import de.studapp2.open.feature.login.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Reference renders of the connect screen. Record with `recordRoborazziDebug`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = RobolectricDeviceQualifiers.Pixel5)
class ConnectSnapshotTest {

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

    /** First contact: nothing typed yet. */
    @Test
    fun addressEmpty() = snapshotMatrix("connect_address_empty") {
        ConnectContent(
            state = ConnectUiState(step = ConnectStep.Address(), address = ""),
            actions = ConnectActions(onScan = {}),
        )
    }

    /** The site answered, but has no Stud.App connection: error and the request card. */
    @Test
    fun address() = snapshotMatrix("connect_address") {
        ConnectContent(
            state = ConnectUiState(
                step = ConnectStep.Address(R.string.connect_error_not_enabled, unconnectedHost = "studip.example.org"),
                address = "studip.example.org",
            ),
            actions = ConnectActions(onScan = {}),
        )
    }

    @Test
    fun discovering() = snapshotMatrix("connect_discovering") {
        // A still frame of the spinner: the endless spin never settles.
        CompositionLocalProvider(LocalInspectionMode provides true) {
            ConnectContent(
                state = ConnectUiState(step = ConnectStep.Discovering(site.id), address = site.id),
                actions = ConnectActions(onScan = {}),
            )
        }
    }

    /** Tablet in landscape: the column keeps its width and stays centred. */
    @Test
    @Config(qualifiers = RobolectricDeviceQualifiers.MediumTablet)
    fun addressTablet() = snapshotMatrix("connect_address_tablet") {
        ConnectContent(
            state = ConnectUiState(step = ConnectStep.Address(), address = ""),
            actions = ConnectActions(onScan = {}),
        )
    }

    @Test
    fun confirm() = snapshotMatrix("connect_confirm") {
        ConnectContent(
            state = ConnectUiState(step = ConnectStep.Confirm(site, canPair = true), address = site.id),
            actions = ConnectActions(),
        )
    }

    /** No code waiting: the browser sign-in is the one way. */
    @Test
    fun confirmBrowser() = snapshotMatrix("connect_confirm_browser") {
        ConnectContent(
            state = ConnectUiState(step = ConnectStep.Confirm(site, canPair = false), address = site.id),
            actions = ConnectActions(),
        )
    }

    /** The code was spent: said in place, the browser sign-in is now the primary action. */
    @Test
    fun codeRejected() = snapshotMatrix("connect_code_rejected") {
        ConnectContent(
            state = ConnectUiState(
                step = ConnectStep.Confirm(site, canPair = false),
                address = site.id,
                message = ConnectMessage(R.string.connect_code_rejected_title, R.string.connect_code_rejected_body),
            ),
            actions = ConnectActions(),
        )
    }

    /** The site refused this account: back at the address with the reason on top. */
    @Test
    fun accessBlocked() = snapshotMatrix("connect_access_blocked") {
        ConnectContent(
            state = ConnectUiState(
                step = ConnectStep.Address(),
                address = site.id,
                message = ConnectMessage(R.string.connect_access_blocked_title, R.string.connect_access_blocked_body),
            ),
            actions = ConnectActions(onScan = {}),
        )
    }

    @Test
    fun connecting() = snapshotMatrix("connect_connecting") {
        // A still frame of the spinner: the endless spin never settles.
        CompositionLocalProvider(LocalInspectionMode provides true) {
            ConnectContent(
                state = ConnectUiState(step = ConnectStep.Connecting(site), address = site.id),
                actions = ConnectActions(),
            )
        }
    }

    @Test
    fun registrationFailed() = snapshotMatrix("connect_registration_failed") {
        ConnectContent(
            state = ConnectUiState(step = ConnectStep.RegistrationFailed(site), address = site.id),
            actions = ConnectActions(),
        )
    }

    @Test
    fun authorizing() = snapshotMatrix("connect_authorizing") {
        // A still frame of the spinner: the endless spin never settles.
        CompositionLocalProvider(LocalInspectionMode provides true) {
            ConnectContent(
                state = ConnectUiState(
                    step = ConnectStep.Confirm(site, canPair = false),
                    address = site.id,
                    authorizing = site,
                ),
                actions = ConnectActions(),
            )
        }
    }

    /** The scanner around the camera picture (black here: no camera under Robolectric). */
    @Test
    fun scanner() = snapshotMatrix("connect_scanner") {
        QrScannerLayout(refused = false, cameraMissing = false, onClose = {})
    }

    @Test
    fun scannerForeignCode() = snapshotMatrix("connect_scanner_foreign_code") {
        QrScannerLayout(refused = true, cameraMissing = false, onClose = {})
    }

    @Test
    fun scannerWithoutCamera() = snapshotMatrix("connect_scanner_no_camera") {
        QrScannerLayout(refused = false, cameraMissing = true, onClose = {})
    }

    @Test
    fun connected() = snapshotMatrix("connect_connected") {
        ConnectContent(
            state = ConnectUiState(step = ConnectStep.Connected(site, "Ada Lovelace"), address = site.id),
            actions = ConnectActions(),
        )
    }
}
