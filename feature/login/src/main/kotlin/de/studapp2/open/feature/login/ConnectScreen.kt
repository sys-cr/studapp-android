// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.login

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.AppAttribution
import de.studapp2.open.core.domain.ContentReport
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.domain.institutionLogoUrl
import de.studapp2.open.ui.components.LoadingView
import de.studapp2.open.ui.components.StudAppInstitutionLogo
import de.studapp2.open.ui.components.StudAppMainNavBar
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppPrimaryButton
import de.studapp2.open.ui.components.WidgetCard
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/** What the connect screen shows, without the view model – also what the snapshot tests render. */
data class ConnectUiState(
    val step: ConnectStep,
    val address: String,
    /** Debug builds: the local test server from the developer's Gradle properties. */
    val devServer: String? = null,
)

/** The user's actions on the connect screen. */
data class ConnectActions(
    val onAddressChange: (String) -> Unit = {},
    val onSubmitAddress: () -> Unit = {},
    val onUseDevServer: (String) -> Unit = {},
    val onScan: (() -> Unit)? = null,
    val onConnectWithCode: () -> Unit = {},
    val onSignInWithBrowser: () -> Unit = {},
    val onBack: () -> Unit = {},
    val onRetryRegistration: () -> Unit = {},
    val onAbandonRegistration: () -> Unit = {},
    val onFinish: () -> Unit = {},
    /** Opens a prepared mail asking the Stud.App support to connect the host. */
    val onRequestConnection: (String) -> Unit = {},
    /** Debug builds only: long-press on the sign-in button enters a demo session. */
    val onDemoSession: ((Organization) -> Unit)? = null,
)

/**
 * Connecting the app to a Stud.IP instance: scan or type the address, check
 * name and host, then connect with the code from the profile page or sign in
 * in the browser.
 */
@Composable
fun ConnectScreen(
    viewModel: ConnectViewModel,
    modifier: Modifier = Modifier,
    devServer: String? = null,
    onDemoSession: ((Organization) -> Unit)? = null,
) {
    val scan = rememberQrScan(onScanned = viewModel::onScanned)
    val step by viewModel.step.collectAsStateWithLifecycle()
    val address by viewModel.address.collectAsStateWithLifecycle()
    val authorizing by viewModel.authorizing.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Box(modifier.fillMaxSize()) {
        ConnectContent(
            state = ConnectUiState(step = step, address = address, devServer = devServer),
            actions = ConnectActions(
                onAddressChange = viewModel::updateAddress,
                onSubmitAddress = viewModel::submitAddress,
                onUseDevServer = { host ->
                    viewModel.updateAddress(host)
                    viewModel.submitAddress()
                },
                onScan = scan.start.takeIf { scan.available },
                onConnectWithCode = viewModel::connectWithCode,
                onSignInWithBrowser = viewModel::signInWithBrowser,
                onBack = viewModel::back,
                onRetryRegistration = viewModel::retryRegistration,
                onAbandonRegistration = viewModel::abandonRegistration,
                onFinish = viewModel::finish,
                onRequestConnection = { host -> launchConnectionRequest(context, host) },
                onDemoSession = onDemoSession,
            ),
        )
        scan.content()
        authorizing?.let { AuthorizingOverlay(org = it, onCancel = viewModel::cancelAuthorizing) }
        message?.let { ConnectMessageDialog(it, viewModel) }
    }
}

@Composable
fun ConnectContent(state: ConnectUiState, actions: ConnectActions, modifier: Modifier = Modifier) {
    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            StudAppMainNavBar(title = stringResource(R.string.connect_title))
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.l, vertical = Spacing.m),
                verticalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                when (val step = state.step) {
                    is ConnectStep.Address -> AddressStep(state, step, actions)
                    is ConnectStep.Discovering -> Progress(stringResource(R.string.connect_discovering, step.address))
                    is ConnectStep.Confirm -> ConfirmStep(step, actions)
                    is ConnectStep.Connecting -> Progress(stringResource(R.string.connect_connecting))
                    is ConnectStep.RegistrationFailed -> RegistrationFailedStep(step, actions)
                    is ConnectStep.Connected -> ConnectedStep(step, actions)
                }
            }
        }
    }
}

@Composable
private fun AddressStep(state: ConnectUiState, step: ConnectStep.Address, actions: ConnectActions) {
    val colors = studAppColors()
    Text(
        text = stringResource(R.string.connect_intro),
        style = MaterialTheme.typography.bodyLarge,
        color = colors.onBackground,
    )
    actions.onScan?.let { scan ->
        StudAppPrimaryButton(text = stringResource(R.string.connect_scan), onClick = scan)
        Text(
            text = stringResource(R.string.connect_or_address),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
    }
    OutlinedTextField(
        value = state.address,
        onValueChange = actions.onAddressChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.connect_address_label)) },
        placeholder = { Text(stringResource(R.string.connect_address_placeholder)) },
        leadingIcon = { Icon(Icons.Default.Language, contentDescription = null) },
        singleLine = true,
        isError = step.errorRes != null,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Go,
        ),
        keyboardActions = KeyboardActions(onGo = { actions.onSubmitAddress() }),
        shape = RoundedCornerShape(Radius.button),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = colors.background.copy(alpha = 0.6f),
            focusedContainerColor = colors.background.copy(alpha = 0.8f),
            unfocusedBorderColor = colors.separator,
            focusedBorderColor = colors.accent,
        ),
    )
    step.errorRes?.let { res ->
        Text(
            text = stringResource(res),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.dangerOnSurface,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    step.unconnectedHost?.let { host -> ConnectionRequestCard(onRequest = { actions.onRequestConnection(host) }) }
    val continueButton = @Composable {
        if (actions.onScan == null) {
            StudAppPrimaryButton(text = stringResource(R.string.connect_continue), onClick = actions.onSubmitAddress)
        } else {
            OutlinedButton(
                onClick = actions.onSubmitAddress,
                modifier = Modifier.fillMaxWidth().height(HitTarget.minimum),
                shape = RoundedCornerShape(Radius.button),
            ) { Text(stringResource(R.string.connect_continue)) }
        }
    }
    continueButton()
    state.devServer?.let { host ->
        TextButton(onClick = { actions.onUseDevServer(host) }) {
            Text(stringResource(R.string.connect_dev_server, host))
        }
    }
    Text(
        text = stringResource(R.string.connect_where_is_code),
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
    )
}

/** The site has no Stud.App connection yet: say so kindly and offer a mail to the Stud.App support. */
@Composable
private fun ConnectionRequestCard(onRequest: () -> Unit) {
    val colors = studAppColors()
    WidgetCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Text(
                text = stringResource(R.string.connect_request_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.connect_request_body),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = onRequest,
                modifier = Modifier.fillMaxWidth().height(HitTarget.minimum),
                shape = RoundedCornerShape(Radius.button),
            ) {
                Icon(Icons.Default.Email, contentDescription = null)
                Spacer(Modifier.padding(start = Spacing.s))
                Text(stringResource(R.string.connect_request_action))
            }
        }
    }
}

/**
 * Opens the mail app with a request for the connection of [host] to the
 * Stud.App support. Nothing leaves the device before the user sends it.
 */
private fun launchConnectionRequest(context: Context, host: String) {
    val uri = ContentReport.mailtoUri(
        address = AppAttribution.SUPPORT_EMAIL,
        subject = context.getString(R.string.connect_request_mail_subject, host),
        body = context.getString(R.string.connect_request_mail_body, host),
    ) ?: return
    runCatching { context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse(uri))) }
}

@Composable
private fun ConfirmStep(step: ConnectStep.Confirm, actions: ConnectActions) {
    val colors = studAppColors()
    val org = step.organization
    Text(
        text = stringResource(R.string.connect_confirm_title),
        style = MaterialTheme.typography.titleLarge,
        color = colors.onBackground,
        modifier = Modifier.semantics { heading() },
    )
    WidgetCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The logo from the site's discovery, loaded from its own host only.
            StudAppInstitutionLogo(logoUrl = org.institutionLogoUrl, size = ICON_SIZE, tint = colors.accent)
            Spacer(Modifier.padding(start = Spacing.m))
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(
                    text = org.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onBackground,
                )
                Text(
                    text = stringResource(R.string.connect_confirm_address, org.id),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.onBackground,
                )
            }
        }
    }
    Text(
        text = stringResource(R.string.connect_confirm_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant,
    )
    if (step.canPair) {
        StudAppPrimaryButton(text = stringResource(R.string.connect_with_code), onClick = actions.onConnectWithCode)
        OutlinedButton(
            onClick = actions.onSignInWithBrowser,
            modifier = Modifier.fillMaxWidth().height(HitTarget.minimum),
            shape = RoundedCornerShape(Radius.button),
        ) { Text(stringResource(R.string.connect_with_browser)) }
    } else {
        StudAppPrimaryButton(
            text = stringResource(R.string.connect_with_browser),
            onClick = actions.onSignInWithBrowser,
        )
    }
    TextButton(onClick = actions.onBack) { Text(stringResource(R.string.connect_other_address)) }
    actions.onDemoSession?.let { demo ->
        TextButton(onClick = { demo(org) }) { Text(stringResource(R.string.connect_demo_session)) }
    }
}

@Composable
private fun RegistrationFailedStep(step: ConnectStep.RegistrationFailed, actions: ConnectActions) {
    val colors = studAppColors()
    Text(
        text = stringResource(R.string.connect_registration_failed_title),
        style = MaterialTheme.typography.titleLarge,
        color = colors.onBackground,
        modifier = Modifier.semantics { heading() },
    )
    Text(
        text = stringResource(R.string.connect_registration_failed_body, step.organization.displayName),
        style = MaterialTheme.typography.bodyLarge,
        color = colors.onBackground,
    )
    StudAppPrimaryButton(text = stringResource(R.string.connect_retry), onClick = actions.onRetryRegistration)
    TextButton(onClick = actions.onAbandonRegistration) { Text(stringResource(R.string.connect_cancel)) }
}

@Composable
private fun ConnectedStep(step: ConnectStep.Connected, actions: ConnectActions) {
    val colors = studAppColors()
    Icon(
        Icons.Default.CheckCircle,
        contentDescription = null,
        tint = colors.success,
        modifier = Modifier.size(ICON_SIZE),
    )
    Text(
        text = stringResource(R.string.connect_connected_title),
        style = MaterialTheme.typography.titleLarge,
        color = colors.onBackground,
        modifier = Modifier.semantics { heading() },
    )
    val org = step.organization
    Text(
        text = step.accountName?.let { stringResource(R.string.connect_connected_as, it, org.displayName) }
            ?: stringResource(R.string.connect_connected_plain, org.displayName),
        style = MaterialTheme.typography.bodyLarge,
        color = colors.onBackground,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    Text(
        text = stringResource(R.string.connect_connected_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant,
    )
    StudAppPrimaryButton(text = stringResource(R.string.connect_open_app), onClick = actions.onFinish)
}

@Composable
private fun Progress(text: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        LoadingView(contentDescription = text, modifier = Modifier.size(PROGRESS_SIZE))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = studAppColors().onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** Shown while the browser sign-in is open, naming the site, with a way back. */
@Composable
private fun AuthorizingOverlay(org: Organization, onCancel: () -> Unit) {
    val colors = studAppColors()
    Box(
        Modifier
            .fillMaxSize()
            .background(colors.background.copy(alpha = 0.92f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(Spacing.xl),
        ) {
            CircularProgressIndicator(color = colors.accent)
            Spacer(Modifier.padding(top = Spacing.l))
            Text(
                text = stringResource(R.string.connect_authorizing_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onBackground,
            )
            Spacer(Modifier.padding(top = Spacing.s))
            Text(
                text = stringResource(R.string.connect_authorizing_desc, org.displayName),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.padding(top = Spacing.l))
            TextButton(onClick = onCancel) { Text(stringResource(R.string.connect_cancel)) }
        }
    }
}

@Composable
private fun ConnectMessageDialog(message: ConnectMessage, viewModel: ConnectViewModel) {
    AlertDialog(
        onDismissRequest = viewModel::dismissMessage,
        title = { Text(stringResource(message.titleRes)) },
        text = { Text(stringResource(message.bodyRes)) },
        confirmButton = {
            if (message.offerBrowser) {
                TextButton(onClick = viewModel::signInWithBrowserFromMessage) {
                    Text(stringResource(R.string.connect_with_browser))
                }
            } else {
                TextButton(onClick = viewModel::dismissMessage) { Text(stringResource(R.string.connect_ok)) }
            }
        },
        dismissButton = if (message.offerBrowser) {
            { TextButton(onClick = viewModel::dismissMessage) { Text(stringResource(R.string.connect_ok)) } }
        } else {
            null
        },
    )
}

private val ICON_SIZE = 40.dp
private val PROGRESS_SIZE = 96.dp
