// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.snapshots

import android.app.Application
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.feature.login.ConnectActions
import de.studapp2.open.feature.login.ConnectContent
import de.studapp2.open.feature.login.ConnectStep
import de.studapp2.open.feature.login.ConnectUiState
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
    fun confirm() = snapshotMatrix("connect_confirm") {
        ConnectContent(
            state = ConnectUiState(step = ConnectStep.Confirm(site, canPair = true), address = site.id),
            actions = ConnectActions(),
        )
    }

    @Test
    fun connected() = snapshotMatrix("connect_connected") {
        ConnectContent(
            state = ConnectUiState(step = ConnectStep.Connected(site, "Ada Lovelace"), address = site.id),
            actions = ConnectActions(),
        )
    }
}
