// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.connect.SiteUrls
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.ui.components.StudAppPrimaryButton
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
 */
internal fun openWebcalSubscription(context: Context, webcalUrl: String): Boolean = runCatching {
    val view = Intent(Intent.ACTION_VIEW, Uri.parse(webcalUrl))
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
 * Bottom sheet for subscribing the personal Stud.IP calendar feed.
 *
 * Where the site's discovery names the key route ([CalendarSubscribeViewModel]),
 * one action does it: the app fetches the key and hands the feed to the system
 * calendar. Otherwise the manual way is shown – links out to the Stud.IP
 * publish page to create the key, takes the key (prefilled + persisted per
 * org), then subscribes. A site that switched the route off after the app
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
    val colors = studAppColors()
    val state = viewModel?.state?.collectAsStateWithLifecycle()?.value
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.l).padding(bottom = Spacing.xl)) {
            Text(
                text = stringResource(R.string.events_subscribe_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.onBackground,
            )
            Spacer(Modifier.height(Spacing.s))
            if (viewModel != null && state != null && state.automatic) {
                AutomaticSubscribe(viewModel = viewModel, state = state, onDismiss = onDismiss)
            } else {
                if (state?.switchedOff == true) {
                    Text(
                        text = stringResource(R.string.events_subscribe_switched_off),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(Spacing.s))
                }
                ManualSubscribe(
                    orgId = orgId,
                    jsonApiBaseUrl = jsonApiBaseUrl,
                    prefs = prefs,
                    onDismiss = onDismiss,
                )
            }
        }
    }
}

/**
 * The one-action way: the plugin hands the key out, the app keeps it and the
 * system calendar gets the feed. The reset stays within reach, because whoever
 * holds the key can read the calendar.
 */
@Composable
private fun AutomaticSubscribe(
    viewModel: CalendarSubscribeViewModel,
    state: CalendarSubscribeViewModel.UiState,
    onDismiss: () -> Unit,
) {
    val colors = studAppColors()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Text(
        text = stringResource(R.string.events_subscribe_automatic_body),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant,
    )
    Spacer(Modifier.height(Spacing.l))
    StudAppPrimaryButton(
        text = stringResource(R.string.events_subscribe_action),
        enabled = !state.working,
        onClick = {
            scope.launch {
                val url = viewModel.subscriptionFromStudIp() ?: return@launch
                openWebcalSubscription(context, url)
                onDismiss()
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
    if (state.failure == CalendarSubscribeViewModel.Failure.FETCH) {
        FailureNote(R.string.events_subscribe_fetch_failed)
    }
    if (state.failure == CalendarSubscribeViewModel.Failure.TOO_MANY_NEW_KEYS) {
        FailureNote(R.string.events_subscribe_too_many_new_keys)
    }
    Spacer(Modifier.height(Spacing.s))
    Text(
        text = stringResource(R.string.events_subscribe_automatic_footer),
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
    )
    Spacer(Modifier.height(Spacing.l))
    OutlinedButton(
        onClick = { scope.launch { viewModel.resetKey() } },
        enabled = !state.working,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.events_subscribe_reset))
    }
    if (state.failure == CalendarSubscribeViewModel.Failure.RESET) {
        FailureNote(R.string.events_subscribe_reset_failed)
    }
    Spacer(Modifier.height(Spacing.s))
    Text(
        text = stringResource(R.string.events_subscribe_reset_footer),
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
    )
}

/** The line under an action that did not work. */
@Composable
private fun FailureNote(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.bodySmall,
        color = studAppColors().dangerOnSurface,
        modifier = Modifier.padding(top = Spacing.xs),
    )
}

/**
 * The way without the plugin: create the key on the Stud.IP publish page in the
 * browser, paste the eight characters here, subscribe.
 */
@Composable
private fun ManualSubscribe(
    orgId: String,
    jsonApiBaseUrl: String,
    prefs: AppPreferences,
    onDismiss: () -> Unit,
) {
    val colors = studAppColors()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val stored by prefs.icalKey(orgId).collectAsStateWithLifecycle(initialValue = null)
    var key by remember { mutableStateOf("") }
    var showInvalid by remember { mutableStateOf(false) }
    // Prefill once the stored key resolves (and the field is still empty).
    LaunchedEffect(stored) {
        if (key.isEmpty() && !stored.isNullOrEmpty()) key = stored!!
    }
    Text(
        text = stringResource(R.string.events_subscribe_body),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant,
    )
    Spacer(Modifier.height(Spacing.m))
    OutlinedButton(
        onClick = { icalProfileUrl(jsonApiBaseUrl)?.let { openUrl(context, it) } },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.events_subscribe_get_key))
    }
    Spacer(Modifier.height(Spacing.m))
    OutlinedTextField(
        value = key,
        onValueChange = {
            key = it.trim()
            showInvalid = false
        },
        label = { Text(stringResource(R.string.events_subscribe_key_hint)) },
        singleLine = true,
        isError = showInvalid,
        modifier = Modifier.fillMaxWidth(),
    )
    if (showInvalid) {
        FailureNote(R.string.events_subscribe_key_invalid)
    }
    Spacer(Modifier.height(Spacing.l))
    StudAppPrimaryButton(
        text = stringResource(R.string.events_subscribe_action),
        onClick = {
            val url = icalWebcalUrl(jsonApiBaseUrl, key)
            if (url == null) {
                showInvalid = true
            } else {
                scope.launch { prefs.setIcalKey(orgId, key) }
                openWebcalSubscription(context, url)
                onDismiss()
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}
