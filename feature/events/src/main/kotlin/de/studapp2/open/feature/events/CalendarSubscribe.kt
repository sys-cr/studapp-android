// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.connect.SiteUrls
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.ui.components.FormSheetAction
import de.studapp2.open.ui.components.StudAppFormSheetHeader
import de.studapp2.open.ui.components.StudAppIcon
import de.studapp2.open.ui.components.StudAppSymbol
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import kotlinx.coroutines.launch

/**
 * Calendar-subscribe helpers – mirror the iOS CalendarSubscribeViewModel. The user
 * creates a personal iCal key on the Stud.IP publish page; the app builds
 * a live `webcal://…/dispatch.php/ical/index/<key>` feed URL the system calendar
 * subscribes to (so the schedule stays in sync instead of being a one-off export).
 */

/**
 * 6 to 32 ASCII letters or digits, the rule of the app-connect route: the core's
 * `IcalExport::makeKey()` makes 8, the plugin 32. ASCII only – `isLetterOrDigit`
 * would also let `ä` or Arabic digits into the URL.
 */
internal fun isValidIcalKey(candidate: String): Boolean = ICAL_KEY.matches(candidate)

private val ICAL_KEY = Regex("[A-Za-z0-9]{6,32}")

/** `https://host/studip/jsonapi.php/v1/` → `https://host/studip/dispatch.php/calendar/calendar/publish`. */
internal fun icalProfileUrl(jsonApiBaseUrl: String): String? =
    SiteUrls.webUrl(jsonApiBaseUrl, "dispatch.php/calendar/calendar/publish")

/** Builds the `webcal://host/studip/dispatch.php/ical/index/<key>` live-feed URL, or null. */
internal fun icalWebcalUrl(jsonApiBaseUrl: String, key: String): String? {
    if (!isValidIcalKey(key)) return null
    val feed = SiteUrls.root(jsonApiBaseUrl)?.resolve("dispatch.php/ical/index/$key") ?: return null
    return "webcal:" + feed.rawSchemeSpecificPart
}

/**
 * Hands the webcal feed to a calendar app so it can subscribe.
 *
 * Through a chooser on purpose: the address carries the personal key, which is
 * the whole read access to the calendar. With a plain `ACTION_VIEW` whichever
 * app registered the scheme would receive it without anyone being asked.
 *
 * @return false when no app takes the feed; the chooser would open empty.
 */
internal fun openWebcalSubscription(context: Context, webcalUrl: String): Boolean = runCatching {
    val view = Intent(Intent.ACTION_VIEW, Uri.parse(webcalUrl))
    if (context.packageManager.queryIntentActivities(view, 0).isEmpty()) return false
    val chooser = Intent.createChooser(view, context.getString(R.string.events_subscribe_choose_app))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(chooser)
    true
}.getOrDefault(false)

/** Opens an https URL in the user's browser (the Stud.IP key-publish page). */
private fun openUrl(context: Context, url: String): Boolean = runCatching {
    context.startActivity(
        Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
    true
}.getOrDefault(false)

/**
 * Bottom sheet for subscribing the personal Stud.IP calendar feed, laid out
 * like the iOS form sheet.
 *
 * Where the site's discovery names the key route ([CalendarSubscribeViewModel]),
 * one action does it: the app fetches the key and hands the feed to the system
 * calendar, with the reset below. Otherwise the manual way is shown: the steps,
 * the Stud.IP publish page in the browser, the key (prefilled and kept per
 * org) and the subscription. A site that switched the route off after the app
 * stored its discovery lands on the manual way too, with a hint why.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalendarSubscribeSheet(
    orgId: String,
    jsonApiBaseUrl: String,
    prefs: AppPreferences,
    onDismiss: () -> Unit,
    viewModel: CalendarSubscribeViewModel? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = subscribeState(viewModel)
    val stored by prefs.icalKey(orgId).collectAsStateWithLifecycle(initialValue = null)
    var key by rememberSaveable { mutableStateOf("") }
    var keyInvalid by rememberSaveable { mutableStateOf(false) }
    var openFailed by rememberSaveable { mutableStateOf(false) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    // Prefill once the stored key resolves (and the field is still empty).
    LaunchedEffect(stored) {
        if (key.isEmpty() && !stored.isNullOrEmpty()) key = stored!!
    }
    val open: (String) -> Unit = { url ->
        if (openWebcalSubscription(context, url)) onDismiss() else openFailed = true
    }
    val profileUrl = icalProfileUrl(jsonApiBaseUrl)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        CalendarSubscribeForm(
            form = SubscribeForm(
                automatic = viewModel != null && state.automatic,
                switchedOff = state.switchedOff,
                key = key,
                keyInvalid = keyInvalid,
                working = state.working,
                failure = state.failure,
                resetDone = state.resetDone,
                canOpenProfile = profileUrl != null,
            ),
            actions = SubscribeFormActions(
                onClose = onDismiss,
                onKeyChange = {
                    key = it.trim()
                    keyInvalid = false
                },
                onOpenProfile = { openProfile(context, profileUrl) },
                onSubscribe = {
                    if (viewModel != null && state.automatic) {
                        scope.launch { viewModel.subscriptionFromStudIp()?.let(open) }
                    } else {
                        subscribeManually(jsonApiBaseUrl, key, onInvalid = { keyInvalid = true }) { url ->
                            // Saved first: opening dismisses the sheet and ends this scope.
                            scope.launch {
                                suspendCatching { prefs.setIcalKey(orgId, key) }
                                open(url)
                            }
                        }
                    }
                },
                onReset = { confirmReset = true },
            ),
        )
    }
    if (confirmReset) {
        ResetKeyDialog(
            onConfirm = {
                confirmReset = false
                viewModel?.startReset()
            },
            onDismiss = { confirmReset = false },
        )
    }
    if (openFailed) SubscribeFailedDialog(onDismiss = { openFailed = false })
}

/** The site side of the sheet; without a view model only the manual way exists. */
@Composable
private fun subscribeState(viewModel: CalendarSubscribeViewModel?): CalendarSubscribeViewModel.UiState =
    viewModel?.state?.collectAsStateWithLifecycle()?.value ?: CalendarSubscribeViewModel.UiState()

private fun openProfile(context: Context, url: String?) {
    if (url != null) openUrl(context, url)
}

/** Builds the feed for [key], or reports the key as invalid. */
private fun subscribeManually(jsonApiBaseUrl: String, key: String, onInvalid: () -> Unit, onUrl: (String) -> Unit) {
    val url = icalWebcalUrl(jsonApiBaseUrl, key)
    if (url == null) onInvalid() else onUrl(url)
}

/** No calendar app took the feed (iOS alert "Subscription could not be opened"). */
@Composable
private fun SubscribeFailedDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.events_subscribe_failed_title)) },
        text = { Text(stringResource(R.string.events_subscribe_failed_body)) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.ok)) } },
    )
}

/** Asks before the key goes: every subscription built on it stops, on other devices too. */
@Composable
private fun ResetKeyDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.events_subscribe_reset_confirm_title)) },
        text = { Text(stringResource(R.string.events_subscribe_reset_confirm_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.events_subscribe_reset), color = studAppColors().dangerOnSurface)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.events_subscribe_reset_cancel)) }
        },
    )
}

/** What the subscribe form shows; see [CalendarSubscribeViewModel.UiState] for the site side. */
data class SubscribeForm(
    val automatic: Boolean,
    val switchedOff: Boolean = false,
    val key: String = "",
    val keyInvalid: Boolean = false,
    val working: Boolean = false,
    val failure: CalendarSubscribeViewModel.Failure? = null,
    val resetDone: Boolean = false,
    val canOpenProfile: Boolean = true,
)

/** Callbacks of the subscribe form. */
data class SubscribeFormActions(
    val onClose: () -> Unit,
    val onKeyChange: (String) -> Unit,
    val onOpenProfile: () -> Unit,
    val onSubscribe: () -> Unit,
    val onReset: () -> Unit,
)

/** Stateless content of the subscribe sheet, sections in the order of the iOS form. */
@Composable
fun CalendarSubscribeForm(form: SubscribeForm, actions: SubscribeFormActions, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.l)
            .padding(bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        StudAppFormSheetHeader(
            title = stringResource(R.string.events_subscribe_title),
            leading = FormSheetAction(
                label = stringResource(R.string.events_subscribe_close),
                onClick = actions.onClose,
            ),
        )
        if (form.automatic) {
            SubscribeSection(form, actions)
            FormSection(footer = stringResource(R.string.events_subscribe_reset_footer)) {
                FormRow(onClick = actions.onReset, enabled = !form.working) {
                    Text(
                        stringResource(R.string.events_subscribe_reset),
                        style = MaterialTheme.typography.bodyLarge,
                        color = studAppColors().dangerOnSurface,
                    )
                }
                if (form.failure == CalendarSubscribeViewModel.Failure.RESET) {
                    FailureNote(R.string.events_subscribe_reset_failed)
                }
                if (form.resetDone) FormCaption(stringResource(R.string.events_subscribe_reset_done))
            }
        } else {
            if (form.switchedOff) {
                FormSection { FormCaption(stringResource(R.string.events_subscribe_switched_off)) }
            }
            StepsSection()
            ProfileSection(enabled = form.canOpenProfile, onClick = actions.onOpenProfile)
            KeySection(key = form.key, invalid = form.keyInvalid, onKeyChange = actions.onKeyChange)
            SubscribeSection(form, actions)
        }
    }
}

/** The three manual steps, numbered in the brand colour. */
@Composable
private fun StepsSection() {
    FormSection(header = stringResource(R.string.events_subscribe_explain_header)) {
        Column(
            Modifier.padding(horizontal = Spacing.l, vertical = Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            listOf(
                R.string.events_subscribe_step1,
                R.string.events_subscribe_step2,
                R.string.events_subscribe_step3,
            ).forEachIndexed { index, step ->
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                    Text(
                        "${index + 1}.",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = studAppColors().accent,
                    )
                    Text(
                        stringResource(step),
                        style = MaterialTheme.typography.bodyLarge,
                        color = studAppColors().onBackground,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileSection(enabled: Boolean, onClick: () -> Unit) {
    val colors = studAppColors()
    FormSection(footer = stringResource(R.string.events_subscribe_open_profile_footer)) {
        FormRow(onClick = onClick, enabled = enabled) {
            StudAppIcon(StudAppSymbol.Home2, contentDescription = null, size = 22.dp, tint = colors.accent)
            Text(
                stringResource(R.string.events_subscribe_open_profile),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.accent,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun KeySection(key: String, invalid: Boolean, onKeyChange: (String) -> Unit) {
    val colors = studAppColors()
    val label = stringResource(R.string.events_subscribe_key_header)
    FormSection(header = label, footer = stringResource(R.string.events_subscribe_key_footer)) {
        TextField(
            value = key,
            onValueChange = onKeyChange,
            placeholder = { Text(stringResource(R.string.events_subscribe_key_placeholder)) },
            singleLine = true,
            isError = invalid,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Ascii,
            ),
            textStyle = MaterialTheme.typography.bodyLarge,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                errorContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                errorIndicatorColor = Color.Transparent,
                focusedTextColor = colors.onBackground,
                unfocusedTextColor = colors.onBackground,
            ),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        )
        if (invalid) FailureNote(R.string.events_subscribe_key_invalid)
    }
}

/** The brand-filled subscribe row with its failure line and the note that the subscription outlives a sign-out. */
@Composable
private fun SubscribeSection(form: SubscribeForm, actions: SubscribeFormActions) {
    FormSection(
        header = if (form.automatic) stringResource(R.string.events_subscribe_automatic_header) else null,
        footer = stringResource(R.string.events_subscribe_action_footer),
    ) {
        FormRow(
            onClick = actions.onSubscribe,
            enabled = !form.working,
            background = studAppColors().accent,
        ) {
            StudAppIcon(StudAppSymbol.Schedule, contentDescription = null, size = 22.dp, tint = Color.White)
            Text(
                stringResource(R.string.events_subscribe_action),
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.Default.EditCalendar,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
        when (form.failure) {
            CalendarSubscribeViewModel.Failure.FETCH -> FailureNote(R.string.events_subscribe_fetch_failed)
            CalendarSubscribeViewModel.Failure.TOO_MANY_NEW_KEYS ->
                FailureNote(R.string.events_subscribe_too_many_new_keys)
            else -> Unit
        }
    }
}

/** A grouped form section: grey header, rounded cell group, grey footer (iOS inset-grouped form). */
@Composable
private fun FormSection(header: String? = null, footer: String? = null, content: @Composable () -> Unit) {
    val colors = studAppColors()
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        header?.let {
            Text(
                it,
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.l).semantics { heading() },
            )
        }
        Column(Modifier.fillMaxWidth().clip(FORM_CELL_SHAPE).background(colors.backgroundSecondary)) { content() }
        footer?.let {
            Text(
                it,
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.l),
            )
        }
    }
}

/** A tappable form cell, at least 48 dp high; dimmed while disabled. */
@Composable
private fun FormRow(
    onClick: () -> Unit,
    enabled: Boolean = true,
    background: Color = Color.Transparent,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(background)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .padding(horizontal = Spacing.l, vertical = Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        content = content,
    )
}

@Composable
private fun FormCaption(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = studAppColors().onSurfaceVariant,
        modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.m),
    )
}

/** The line under an action that did not work. */
@Composable
private fun FailureNote(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.labelSmall,
        color = studAppColors().dangerOnSurface,
        modifier = Modifier.padding(start = Spacing.l, end = Spacing.l, bottom = Spacing.m),
    )
}

private val FORM_CELL_SHAPE = RoundedCornerShape(10.dp)

private const val DISABLED_ALPHA = 0.5f
