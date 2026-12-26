// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.login

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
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
import de.studapp2.open.ui.components.ButtonSize
import de.studapp2.open.ui.components.StudAppInstitutionLogo
import de.studapp2.open.ui.components.StudAppMainNavBar
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppPrimaryButton
import de.studapp2.open.ui.components.StudAppSpinner
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.hyphenated
import de.studapp2.open.ui.theme.isLargeTextScale
import de.studapp2.open.ui.theme.studAppColors

/** What the connect screen shows, without the view model; also what the snapshot tests render. */
data class ConnectUiState(
    val step: ConnectStep,
    val address: String,
    /** Debug builds: the local test server from the developer's Gradle properties. */
    val devServer: String? = null,
    /** The site whose browser sign-in is open; covers the screen until it ends. */
    val authorizing: Organization? = null,
    /** Why the last step did not go on, shown in place as on iOS; gone with the next action. */
    val message: ConnectMessage? = null,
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
    val onCancelAuthorizing: () -> Unit = {},
    /** Opens a prepared mail asking the Stud.App support to connect the host. */
    val onRequestConnection: (String) -> Unit = {},
    /** Debug builds only: a demo session without signing in. */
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
            state = ConnectUiState(
                step = step,
                address = address,
                devServer = devServer,
                authorizing = authorizing,
                message = message,
            ),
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
                onCancelAuthorizing = viewModel::cancelAuthorizing,
                onRequestConnection = { host -> launchConnectionRequest(context, host) },
                onDemoSession = onDemoSession,
            ),
        )
        scan.content()
    }
}

/**
 * The connect screen without the view model. One column of at most
 * [CONTENT_MAX_WIDTH], centred on tablets and in landscape, clear of the
 * navigation bar, the cutouts and the keyboard.
 */
@Composable
fun ConnectContent(state: ConnectUiState, actions: ConnectActions, modifier: Modifier = Modifier) {
    StudAppPageBackground(modifier = modifier) {
        // While the browser sign-in runs, the overlay is all TalkBack reads.
        val hidden = if (state.authorizing != null) Modifier.clearAndSetSemantics {} else Modifier
        Column(Modifier.fillMaxSize().then(hidden)) {
            StudAppMainNavBar(title = stringResource(R.string.connect_title))
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.l, vertical = Spacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier = Modifier.widthIn(max = CONTENT_MAX_WIDTH).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.l),
                ) {
                    when (val step = state.step) {
                        is ConnectStep.Address -> AddressStep(state, step.errorRes, step.unconnectedHost, actions)
                        is ConnectStep.Discovering -> AddressStep(state, null, null, actions, discovering = true)
                        is ConnectStep.Confirm -> ConfirmStep(step.organization, step.canPair, state.message, actions)
                        is ConnectStep.Connecting -> ConfirmStep(step.organization, false, null, actions, busy = true)
                        is ConnectStep.RegistrationFailed -> RegistrationFailedStep(step, actions)
                        is ConnectStep.Connected -> ConnectedStep(step, state.message, actions)
                    }
                }
            }
        }
        state.authorizing?.let { AuthorizingOverlay(org = it, onCancel = actions.onCancelAuthorizing) }
    }
}

// ── Address ──────────────────────────────────────────────────────────────────

@Composable
private fun AddressStep(
    state: ConnectUiState,
    errorRes: Int?,
    unconnectedHost: String?,
    actions: ConnectActions,
    discovering: Boolean = false,
) {
    val colors = studAppColors()
    state.message?.let { MessageBanner(it) }
    Text(
        text = stringResource(R.string.connect_intro),
        style = MaterialTheme.typography.bodyLarge,
        color = colors.onSurfaceVariant,
    )
    actions.onScan?.let { scan ->
        StudAppPrimaryButton(
            text = stringResource(R.string.connect_scan),
            onClick = scan,
            size = ButtonSize.Large,
            leadingIcon = Icons.Default.QrCodeScanner,
            enabled = !discovering,
        )
    }
    AddressField(
        address = state.address,
        isError = errorRes != null,
        enabled = !discovering,
        onAddressChange = actions.onAddressChange,
        onSubmit = actions.onSubmitAddress,
    )
    errorRes?.let { ErrorLine(stringResource(it)) }
    if (unconnectedHost != null) ConnectionRequestCard(onRequest = { actions.onRequestConnection(unconnectedHost) })
    val continueLabel = stringResource(if (discovering) R.string.connect_checking else R.string.connect_continue)
    if (actions.onScan == null) {
        StudAppPrimaryButton(
            text = continueLabel,
            onClick = actions.onSubmitAddress,
            size = ButtonSize.Large,
            enabled = state.address.isNotBlank(),
            isLoading = discovering,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    } else {
        ConnectTonalButton(
            text = continueLabel,
            onClick = actions.onSubmitAddress,
            enabled = state.address.isNotBlank(),
            isLoading = discovering,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    state.devServer?.let { host ->
        ConnectTextButton(
            text = stringResource(R.string.connect_dev_server, host),
            onClick = { actions.onUseDevServer(host) },
            enabled = !discovering,
        )
    }
}

/**
 * The address on a calm filled field with its label above and a hint below,
 * as on iOS. The label is read with the field, not as a line of its own.
 */
@Composable
private fun AddressField(
    address: String,
    isError: Boolean,
    enabled: Boolean,
    onAddressChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val colors = studAppColors()
    val label = stringResource(R.string.connect_address_label)
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(Radius.button)
    val outline = when {
        isError -> colors.dangerOnSurface
        focused -> colors.accent
        else -> Color.Transparent
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleLarge,
            color = colors.onBackground,
            modifier = Modifier.clearAndSetSemantics {},
        )
        TextField(
            value = address,
            onValueChange = onAddressChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = HitTarget.minimum)
                .border(width = FIELD_OUTLINE, color = outline, shape = shape)
                .semantics { contentDescription = label },
            enabled = enabled,
            textStyle = MaterialTheme.typography.bodyLarge,
            placeholder = {
                Text(
                    text = stringResource(R.string.connect_address_placeholder),
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            singleLine = true,
            isError = isError,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { onSubmit() }),
            shape = shape,
            interactionSource = interaction,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = colors.backgroundSecondary,
                unfocusedContainerColor = colors.backgroundSecondary,
                disabledContainerColor = colors.backgroundSecondary,
                errorContainerColor = colors.backgroundSecondary,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                errorIndicatorColor = Color.Transparent,
                focusedTextColor = colors.onBackground,
                unfocusedTextColor = colors.onBackground,
                disabledTextColor = colors.onSurfaceVariant,
                errorTextColor = colors.onBackground,
                focusedPlaceholderColor = colors.onSurfaceVariant,
                unfocusedPlaceholderColor = colors.onSurfaceVariant,
                disabledPlaceholderColor = colors.onSurfaceVariant,
                errorPlaceholderColor = colors.onSurfaceVariant,
                cursorColor = colors.accent,
                errorCursorColor = colors.dangerOnSurface,
            ),
        )
        Text(
            text = stringResource(R.string.connect_address_hint),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
        )
    }
}

/** Why the last attempt did not go on, with a mark so it does not rely on colour alone. */
@Composable
private fun ErrorLine(text: String, title: String? = null) {
    val colors = studAppColors()
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Icon(
            Icons.Outlined.ErrorOutline,
            contentDescription = null,
            tint = colors.dangerOnSurface,
            modifier = Modifier.padding(top = Spacing.xxs).size(MARK_SIZE),
        )
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            title?.let {
                Text(text = it, style = MaterialTheme.typography.titleSmall, color = colors.dangerOnSurface)
            }
            Text(text = text, style = MaterialTheme.typography.bodySmall, color = colors.dangerOnSurface)
        }
    }
}

/**
 * A message that sent the person back to the address (access refused): a
 * banner at the top on the grouped surface, as the iOS connect notices.
 */
@Composable
private fun MessageBanner(message: ConnectMessage) {
    val colors = studAppColors()
    ConnectCard(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Icon(
                Icons.Outlined.Info,
                contentDescription = null,
                tint = colors.info,
                modifier = Modifier.padding(top = Spacing.xxs).size(MARK_SIZE),
            )
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(
                    text = stringResource(message.titleRes),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onBackground,
                )
                Text(
                    text = stringResource(message.bodyRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onBackground,
                )
            }
        }
    }
}

/** The site has no Stud.App connection yet: say so kindly and offer a mail to the Stud.App support. */
@Composable
private fun ConnectionRequestCard(onRequest: () -> Unit) {
    val colors = studAppColors()
    ConnectCard {
        Text(
            text = stringResource(R.string.connect_request_title),
            style = MaterialTheme.typography.titleLarge,
            color = colors.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.connect_request_body),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.xs))
        ConnectTonalButton(
            text = stringResource(R.string.connect_request_action),
            onClick = onRequest,
            icon = Icons.Outlined.Email,
        )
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

// ── Confirmation ─────────────────────────────────────────────────────────────

/**
 * The site answered: name and host to check, then connect. [busy]: the code
 * is redeemed or the device registered; the primary button shows it.
 */
@Composable
private fun ConfirmStep(
    org: Organization,
    canPair: Boolean,
    message: ConnectMessage?,
    actions: ConnectActions,
    busy: Boolean = false,
) {
    val colors = studAppColors()
    StepTitle(stringResource(R.string.connect_confirm_title))
    InstitutionCard(org)
    if (!busy) {
        Text(
            text = stringResource(
                if (canPair) R.string.connect_confirm_pairing_hint else R.string.connect_confirm_browser_hint,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
    message?.let { ErrorLine(stringResource(it.bodyRes), title = stringResource(it.titleRes)) }
    StudAppPrimaryButton(
        text = stringResource(
            when {
                busy -> R.string.connect_connecting
                canPair -> R.string.connect_with_code
                else -> R.string.connect_with_browser
            },
        ),
        onClick = if (canPair) actions.onConnectWithCode else actions.onSignInWithBrowser,
        size = ButtonSize.Large,
        leadingIcon = if (canPair) Icons.Default.Link else Icons.Default.Language,
        isLoading = busy,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    if (!busy) ConfirmWaysOut(org, canPair, actions)
}

/** The quiet ways out of the confirmation, close together as one group under the primary action. */
@Composable
private fun ConfirmWaysOut(org: Organization, canPair: Boolean, actions: ConnectActions) {
    Column {
        if (canPair) {
            ConnectTextButton(
                text = stringResource(R.string.connect_with_browser_instead),
                onClick = actions.onSignInWithBrowser,
            )
        }
        ConnectTextButton(text = stringResource(R.string.connect_other_address), onClick = actions.onBack)
        actions.onDemoSession?.let { demo ->
            ConnectTextButton(text = stringResource(R.string.connect_demo_session), onClick = { demo(org) })
        }
    }
}

/**
 * Name and host of the site, the host set apart in a fixed-width face: it is
 * what the person checks. At large type the logo goes above the name.
 */
@Composable
private fun InstitutionCard(org: Organization) {
    val colors = studAppColors()
    ConnectCard(Modifier.semantics(mergeDescendants = true) {}) {
        val logo = @Composable {
            // The logo from the site's discovery, loaded from its own host only.
            StudAppInstitutionLogo(logoUrl = org.institutionLogoUrl, size = LOGO_SIZE, tint = colors.accent)
        }
        val name = @Composable {
            Text(
                text = org.displayName,
                style = MaterialTheme.typography.headlineSmall.hyphenated(),
                color = colors.onBackground,
            )
        }
        if (isLargeTextScale()) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                logo()
                name()
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                logo()
                name()
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(
                text = stringResource(R.string.connect_confirm_host_label),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
            Text(
                text = org.id,
                style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                color = colors.onBackground,
            )
        }
    }
}

// ── Outcomes ─────────────────────────────────────────────────────────────────

@Composable
private fun RegistrationFailedStep(step: ConnectStep.RegistrationFailed, actions: ConnectActions) {
    StepTitle(stringResource(R.string.connect_registration_failed_title), announce = true)
    Text(
        text = stringResource(R.string.connect_registration_failed_body, step.organization.displayName),
        style = MaterialTheme.typography.bodyLarge,
        color = studAppColors().onSurfaceVariant,
    )
    StudAppPrimaryButton(
        text = stringResource(R.string.connect_retry),
        onClick = actions.onRetryRegistration,
        size = ButtonSize.Large,
        leadingIcon = Icons.Default.Refresh,
    )
    ConnectTextButton(text = stringResource(R.string.connect_cancel), onClick = actions.onAbandonRegistration)
}

@Composable
private fun ConnectedStep(step: ConnectStep.Connected, message: ConnectMessage?, actions: ConnectActions) {
    val colors = studAppColors()
    Icon(
        Icons.Default.CheckCircle,
        contentDescription = null,
        tint = colors.success,
        modifier = Modifier.size(SUCCESS_MARK_SIZE),
    )
    StepTitle(stringResource(R.string.connect_connected_title), announce = true)
    step.accountName?.let { name ->
        Text(
            text = stringResource(R.string.connect_connected_user, name),
            style = MaterialTheme.typography.titleLarge,
            color = colors.onBackground,
        )
    }
    InstitutionCard(step.organization)
    Text(
        text = stringResource(R.string.connect_connected_hint),
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
    )
    message?.let { ErrorLine(stringResource(it.bodyRes), title = stringResource(it.titleRes)) }
    StudAppPrimaryButton(
        text = stringResource(R.string.connect_open_app),
        onClick = actions.onFinish,
        size = ButtonSize.Large,
        leadingIcon = Icons.AutoMirrored.Filled.ArrowForward,
    )
}

/**
 * Covers the screen while the browser sign-in is open: names the site, says
 * what happens, and offers a way back (also the system back gesture). Takes
 * every touch, so nothing behind it can be pressed meanwhile.
 */
@Composable
private fun AuthorizingOverlay(org: Organization, onCancel: () -> Unit) {
    val colors = studAppColors()
    BackHandler(onBack = onCancel)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background.copy(alpha = OVERLAY_ALPHA))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            }
            .semantics { isTraversalGroup = true },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .widthIn(max = CONTENT_MAX_WIDTH)
                .padding(horizontal = Spacing.xl, vertical = Spacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StudAppSpinner(color = colors.accent, modifier = Modifier.size(SPINNER_SIZE))
            Spacer(Modifier.height(Spacing.xl))
            Text(
                text = stringResource(R.string.connect_authorizing_title),
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
            )
            Spacer(Modifier.height(Spacing.s))
            Text(
                text = org.displayName,
                style = MaterialTheme.typography.titleLarge.hyphenated(),
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Spacing.s))
            Text(
                text = stringResource(R.string.connect_authorizing_desc),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Spacing.l))
            ConnectTextButton(text = stringResource(R.string.connect_cancel), onClick = onCancel)
        }
    }
}

// ── Pieces ───────────────────────────────────────────────────────────────────

/** The heading of a step; [announce] reads it out when the step appears. */
@Composable
private fun StepTitle(text: String, announce: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineMedium.hyphenated(),
        color = studAppColors().onBackground,
        modifier = Modifier.semantics {
            heading()
            if (announce) liveRegion = LiveRegionMode.Polite
        },
    )
}

/** A calm grouped surface, as the iOS cards on `backgroundSecondary`. */
@Composable
private fun ConnectCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(studAppColors().backgroundSecondary, RoundedCornerShape(Radius.card))
            .padding(Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        content = content,
    )
}

/**
 * The second action of a step, under the primary one: a soft brand tint
 * instead of an outline, as the bordered buttons on iOS.
 */
@Composable
private fun ConnectTonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    isLoading: Boolean = false,
) {
    val colors = studAppColors()
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = HitTarget.minimum),
        enabled = enabled && !isLoading,
        shape = RoundedCornerShape(Radius.button),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.accentSoft,
            contentColor = colors.accentOnSoft,
            disabledContainerColor = colors.accentSoft.copy(alpha = if (isLoading) 1f else DISABLED_ALPHA),
            disabledContentColor = colors.accentOnSoft.copy(alpha = if (isLoading) 1f else DISABLED_ALPHA),
        ),
        elevation = null,
    ) {
        when {
            isLoading -> StudAppSpinner(
                color = colors.accentOnSoft,
                strokeWidth = 2.dp,
                modifier = Modifier.size(INLINE_SPINNER_SIZE),
            )
            icon != null -> Icon(icon, contentDescription = null, modifier = Modifier.size(MARK_SIZE))
        }
        if (isLoading || icon != null) Spacer(Modifier.width(Spacing.s))
        Text(text = text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

/** A quiet way out (another address, cancel): centred text on the whole width. */
@Composable
private fun ConnectTextButton(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = HitTarget.minimum),
    ) {
        Text(text = text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
}

/** Widest the column gets on tablets and in landscape; matches iOS. */
private val CONTENT_MAX_WIDTH = 560.dp
private val LOGO_SIZE = 28.dp
private val SUCCESS_MARK_SIZE = 48.dp
private val SPINNER_SIZE = 48.dp
private val INLINE_SPINNER_SIZE = 18.dp
private val MARK_SIZE = 20.dp
private val FIELD_OUTLINE = 1.5.dp
private const val OVERLAY_ALPHA = 0.97f
private const val DISABLED_ALPHA = 0.5f
