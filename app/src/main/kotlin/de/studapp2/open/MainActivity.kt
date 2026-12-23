// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.app.Activity
import android.os.Bundle
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.ReportDrawn
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import de.studapp2.open.core.auth.AuthGateway
import de.studapp2.open.core.domain.AccessibilityMode
import de.studapp2.open.core.domain.ThemePreference
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.feature.login.ConnectScreen
import de.studapp2.open.feature.login.ConnectViewModel
import de.studapp2.open.ui.theme.StudAppTheme
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Exclude content from the recents/app-switcher snapshot and screen
        // captures (no PII thumbnail leak). On in every build; only a debug build
        // made with an explicit Gradle property turns it off for screenshot tooling.
        if (!BuildConfig.ALLOW_SCREEN_CAPTURE) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        }
        // Edge to edge: the theme makes the bars transparent and opens the
        // cutouts; the content handles the insets itself.
        window.setDecorFitsSystemWindows(false)
        setContent {
            // App-wide appearance override from settings (System/Light/Dark).
            val prefs: AppPreferences = koinInject()
            val themePref by prefs.theme.collectAsStateWithLifecycle(
                ThemePreference.System,
            )
            val darkTheme = when (themePref) {
                ThemePreference.System ->
                    isSystemInDarkTheme()
                ThemePreference.Light -> false
                ThemePreference.Dark -> true
            }
            // Bar icons follow the app's mode, which can differ from the system's.
            SideEffect {
                val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                window.insetsController?.setSystemBarsAppearance(if (darkTheme) 0 else light, light)
            }
            // App-internal low-barrier mode (Settings toggle) → opaque surfaces.
            val a11yMode by prefs.accessibilityMode.collectAsStateWithLifecycle(
                AccessibilityMode.Standard,
            )
            val lowBarrier = a11yMode == AccessibilityMode.LowBarrier
            // The site's scheme needs the signed-in org; the root model is the
            // one AppRoot uses (same activity scope).
            val rootViewModel: RootViewModel = koinViewModel()
            val route by rootViewModel.route.collectAsStateWithLifecycle()
            val scheme = rememberActiveColorScheme((route as? AppRoute.LoggedIn)?.session?.orgId)
            StudAppTheme(darkTheme = darkTheme, lowBarrier = lowBarrier, scheme = scheme) {
                AppRoot()
            }
        }
    }
}

@Composable
private fun AppRoot() {
    val rootViewModel: RootViewModel = koinViewModel()
    val sessionStores: SessionViewModelStores = viewModel()
    val route by rootViewModel.route.collectAsStateWithLifecycle()
    val teardownOutcome by rootViewModel.teardownOutcome.collectAsStateWithLifecycle()

    when (val r = route) {
        is AppRoute.Loading -> Box(Modifier.fillMaxSize())
        is AppRoute.LoggedOut -> {
            // Nothing of the ended session may keep polling or refreshing.
            LaunchedEffect(Unit) { sessionStores.endSession() }
            ConnectRoute()
        }
        is AppRoute.StoreUnavailable -> {
            val context = LocalContext.current
            StoreRecoveryScreen(phase = r.phase, onRecover = { rootViewModel.recoverStore { restartApp(context) } })
        }
        is AppRoute.LoggedIn -> SessionViewModelScope(r.session) {
            MainShell(
                session = r.session,
                onLogout = rootViewModel::logout,
            )
            // Operator notice: a blocking dialog over the shell, shown
            // once per site after connecting until its version is confirmed.
            val pendingDisclaimer by rootViewModel.pendingDisclaimer.collectAsStateWithLifecycle()
            pendingDisclaimer?.let {
                DisclaimerDialog(it.disclaimer, onConfirm = rootViewModel::confirmDisclaimer)
            }
        }
    }
    teardownOutcome?.let { TeardownOutcomeDialog(it, onDismiss = rootViewModel::acknowledgeTeardown) }

    // A failed app call the app would otherwise swallow: shown once as a
    // plain dialog carrying the status, the app-connect code and the log
    // reference, so the person can report it. Not session-ending.
    val serverProblem by rootViewModel.serverProblem.collectAsStateWithLifecycle()
    serverProblem?.let { ServerProblemDialog(it, onDismiss = rootViewModel::dismissServerProblem) }
}

/**
 * Tells the user how a wipe ended: always after "delete all data" (they asked
 * for it), after a sign-out only when a step failed – then something of the
 * old session may still be on the device, and they should know.
 */
@Composable
private fun TeardownOutcomeDialog(outcome: TeardownOutcome, onDismiss: () -> Unit) {
    val failed = outcome.failedSteps.isNotEmpty()
    if (outcome.reason == TeardownReason.DeviceRemoved) {
        DeviceRemovedDialog(outcome, onDismiss)
        return
    }
    if (outcome.reason in ACCESS_REFUSALS) {
        AccessRefusedDialog(outcome, onDismiss)
        return
    }
    if (!failed && outcome.reason == TeardownReason.SignOut) {
        LaunchedEffect(outcome) { onDismiss() }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (failed) R.string.teardown_incomplete_title else R.string.teardown_done_title))
        },
        text = {
            Text(
                if (failed) {
                    stringResource(R.string.teardown_incomplete_body, outcome.failedSteps.joinToString(", "))
                } else {
                    stringResource(R.string.teardown_done_body)
                },
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.teardown_ok)) } },
    )
}

/** Session ends the site caused by refusing the app; each has its own message. */
private val ACCESS_REFUSALS = setOf(
    TeardownReason.AccessBlocked,
    TeardownReason.AccessPrivileged,
    TeardownReason.AttestationRequired,
    TeardownReason.AttestationInvalid,
)

/**
 * The site ended the session: said plainly, with the host, since the user did
 * not sign out. The connect screen behind it already offers the host again.
 */
@Composable
private fun DeviceRemovedDialog(outcome: TeardownOutcome, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.device_removed_title)) },
        text = {
            val body = stringResource(R.string.device_removed_body, outcome.siteId.orEmpty())
            val incomplete = if (outcome.failedSteps.isEmpty()) {
                ""
            } else {
                "\n\n" + stringResource(R.string.teardown_incomplete_body, outcome.failedSteps.joinToString(", "))
            }
            Text(body + incomplete)
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.teardown_ok)) } },
    )
}

/**
 * The plugin refused the person's app access: root blocked them, the
 * operator keeps admin and root out, or the app check refused the app. Said
 * plainly, with the host, and what the person can do. The connect screen behind it offers the
 * host again.
 */
@Composable
private fun AccessRefusedDialog(outcome: TeardownOutcome, onDismiss: () -> Unit) {
    val (title, bodyRes) = when (outcome.reason) {
        TeardownReason.AccessBlocked -> R.string.access_blocked_title to R.string.access_blocked_body
        TeardownReason.AttestationRequired -> R.string.attestation_required_title to R.string.attestation_required_body
        TeardownReason.AttestationInvalid -> R.string.attestation_invalid_title to R.string.attestation_invalid_body
        else -> R.string.access_privileged_title to R.string.access_privileged_body
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            val body = stringResource(bodyRes, outcome.siteId.orEmpty())
            val incomplete = if (outcome.failedSteps.isEmpty()) {
                ""
            } else {
                "\n\n" + stringResource(R.string.teardown_incomplete_body, outcome.failedSteps.joinToString(", "))
            }
            Text(body + incomplete)
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.teardown_ok)) } },
    )
}

/** Connecting a site, with the browser sign-in launched via the Activity Result API. */
@Composable
private fun ConnectRoute() {
    val viewModel: ConnectViewModel = koinViewModel()
    val authGateway: AuthGateway = koinInject()
    val authRequest by viewModel.authRequest.collectAsStateWithLifecycle()
    // The connect screen needs nothing from the network to draw.
    ReportDrawn()

    // The site being signed in to lives in the ViewModel and its
    // SavedStateHandle, so neither an Activity recreation nor a process death
    // while the Custom Tab is in front can drop the pending result.
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        // RESULT_CANCELED (user dismissed the Custom Tab) → null = clean cancel.
        viewModel.onAuthResult(resultIntent = if (result.resultCode == Activity.RESULT_OK) result.data else null)
    }

    // When the ViewModel asks for a site's sign-in, launch its Custom Tab.
    LaunchedEffect(authRequest) {
        val org = authRequest ?: return@LaunchedEffect
        viewModel.authRequestConsumed()
        runCatching { launcher.launch(authGateway.buildAuthIntent(org)) }
            .onFailure { viewModel.onAuthResult(null) }
    }

    ConnectScreen(
        viewModel = viewModel,
        devServer = devServerHost(),
        // Debug builds only (see BuildVariant.kt): a demo session without tokens.
        onDemoSession = rememberDemoLogin(),
    )
}
