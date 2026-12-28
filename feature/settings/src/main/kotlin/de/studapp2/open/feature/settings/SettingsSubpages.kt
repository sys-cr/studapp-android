// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import de.studapp2.open.core.domain.HiddenAuthor
import de.studapp2.open.core.domain.SessionReminderLeadTime
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import java.text.DateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale

/** A settings page: the pushed header and its groups, as iOS `SettingsSubpage`. */
@Composable
internal fun SettingsSubpage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backTitle: String = stringResource(R.string.settings_title),
    content: @Composable ColumnScope.() -> Unit,
) {
    StudAppPageBackground(modifier) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottomBarInset())) {
            SettingsNavBar(title = title, onBack = onBack, backTitle = backTitle)
            Column(
                Modifier.padding(horizontal = Spacing.l, vertical = Spacing.m),
                verticalArrangement = Arrangement.spacedBy(Spacing.l),
            ) {
                content()
                Spacer(Modifier.height(Spacing.xl))
            }
        }
    }
}

/** Background refresh and notifications about new content, then the reminders before sessions. */
@Composable
fun NotificationSettingsScreen(
    state: SettingsUiState,
    actions: SettingsPreferenceActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsSubpage(stringResource(R.string.settings_notifications_page), onBack, modifier) {
        SettingsGroup(
            title = stringResource(R.string.settings_section_sync),
            footer = stringResource(R.string.settings_sync_footer),
        ) {
            ToggleRow(
                title = stringResource(R.string.settings_bg_sync_title),
                subtitle = stringResource(R.string.settings_bg_sync_subtitle),
                checked = state.backgroundSyncEnabled,
                onCheckedChange = actions.onBackgroundSyncChange,
            )
            RowDivider()
            ToggleRow(
                title = stringResource(R.string.settings_notifications_title),
                subtitle = stringResource(R.string.settings_notifications_subtitle),
                checked = state.notificationsEnabled,
                onCheckedChange = actions.onNotificationsChange,
                enabled = state.backgroundSyncEnabled,
            )
            if (state.notificationsRefused) PermissionRefusedNote("settings.notifications.refused")
        }
        SessionRemindersGroup(state, actions)
    }
}

/** Reminders before sessions: the switch and, when on, the lead time as a menu. */
@Composable
private fun SessionRemindersGroup(state: SettingsUiState, actions: SettingsPreferenceActions) {
    SettingsGroup(
        title = stringResource(R.string.settings_reminders_header),
        footer = stringResource(R.string.settings_reminders_footer),
    ) {
        ToggleRow(
            title = stringResource(R.string.settings_reminders_title),
            subtitle = stringResource(R.string.settings_reminders_subtitle),
            checked = state.sessionRemindersEnabled,
            onCheckedChange = actions.onSessionRemindersChange,
            modifier = Modifier.testTag("settings.toggle.reminders"),
        )
        if (state.sessionRemindersEnabled) {
            RowDivider()
            MenuPickerRow(
                title = stringResource(R.string.settings_reminders_lead_title),
                options = SessionReminderLeadTime.entries.map { it.minutes to stringResource(reminderLeadLabel(it)) },
                selected = SessionReminderLeadTime.fromMinutes(state.sessionReminderLeadMinutes).minutes,
                onSelect = actions.onSessionReminderLeadChange,
                modifier = Modifier.testTag("settings.reminders.lead"),
            )
        }
        if (state.sessionRemindersRefused) PermissionRefusedNote("settings.reminders.refused")
    }
}

/** Why a switch stayed off: the system does not allow the app to notify. */
@Composable
private fun PermissionRefusedNote(tag: String) {
    Text(
        stringResource(R.string.settings_reminders_refused),
        style = MaterialTheme.typography.labelMedium,
        color = studAppColors().dangerOnSurface,
        modifier = Modifier.padding(bottom = Spacing.xs).testTag(tag),
    )
}

/** "30 minutes before" for a lead time. */
internal fun reminderLeadLabel(lead: SessionReminderLeadTime): Int = when (lead) {
    SessionReminderLeadTime.Minutes10 -> R.string.settings_reminders_lead_10
    SessionReminderLeadTime.Minutes30 -> R.string.settings_reminders_lead_30
    SessionReminderLeadTime.Hour1 -> R.string.settings_reminders_lead_60
}

/** The state of the permissions and, last, the way to the privacy policy. */
@Composable
fun PrivacySettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenPrivacyPolicy: () -> Unit = {},
) {
    SettingsSubpage(stringResource(R.string.settings_section_privacy), onBack, modifier) {
        PermissionsGroup()
        // The same policy page as under "Legal & data": the app's policy and,
        // where the site names one, the institution's.
        SettingsGroup(title = null, footer = stringResource(R.string.settings_privacy_device_footer)) {
            SettingsLinkRow(
                icon = Icons.Outlined.Shield,
                title = stringResource(R.string.settings_privacy_policy),
                onClick = onOpenPrivacyPolicy,
                modifier = Modifier.testTag("settings.privacy.policy"),
            )
        }
    }
}

/** Whether the system lets the app post notifications right now. */
private fun notificationsAllowed(context: Context): Boolean =
    NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

/** [notificationsAllowed], read again on return from the system settings or a permission dialog. */
@Composable
internal fun rememberNotificationsAllowed(): Boolean {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(notificationsAllowed(context)) }
    LifecycleResumeEffect(Unit) {
        allowed = notificationsAllowed(context)
        onPauseOrDispose { }
    }
    return allowed
}

/** Whether the notification and camera permissions are granted, with a way to the system settings. */
@Composable
private fun PermissionsGroup() {
    val context = LocalContext.current
    var notifications by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf(false) }
    // Re-read on return from the system settings.
    LifecycleResumeEffect(Unit) {
        notifications = notificationsAllowed(context)
        camera = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        onPauseOrDispose { }
    }
    SettingsGroup(
        title = stringResource(R.string.settings_permissions_header),
        footer = stringResource(R.string.settings_permissions_footer),
    ) {
        SettingsValueRow(
            title = stringResource(R.string.settings_permission_notifications_title),
            subtitle = stringResource(R.string.settings_permission_notifications_subtitle),
            value = stringResource(permissionLabel(notifications)),
            emphasised = true,
        )
        RowDivider()
        SettingsValueRow(
            title = stringResource(R.string.settings_permission_camera_title),
            subtitle = stringResource(R.string.settings_permission_camera_subtitle),
            value = stringResource(permissionLabel(camera)),
            emphasised = true,
        )
        RowDivider()
        OpenElsewhereRow(
            title = stringResource(R.string.settings_permissions_open_system),
            onClick = {
                context.startSettings(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    ),
                )
            },
            modifier = Modifier.testTag("settings.permissions.open_system"),
        )
    }
}

private fun permissionLabel(granted: Boolean): Int =
    if (granted) R.string.settings_permission_allowed else R.string.settings_permission_not_allowed

/** Opens a system settings page; a device without it does nothing. */
private fun Context.startSettings(intent: Intent) {
    runCatching { startActivity(intent) }
}

/**
 * App language, as on iOS: the language the app shows, the way to the app's
 * language in the Android settings (closed while the Stud.IP profile decides)
 * and, where the site tells the app the profile language, the switch to
 * follow it.
 */
@Composable
fun LanguageSettingsScreen(
    state: SettingsUiState,
    actions: SettingsPreferenceActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val following = state.followStudIpLanguage && state.studIpLanguageAvailable
    val footer = if (following) R.string.settings_language_footer_follow else R.string.settings_language_footer
    SettingsSubpage(stringResource(R.string.settings_section_language), onBack, modifier) {
        SettingsGroup(title = null, footer = stringResource(footer)) {
            SettingsValueRow(
                title = stringResource(R.string.settings_language_current),
                value = currentLanguageName(LocalConfiguration.current.locales[0]),
                emphasised = true,
            )
            RowDivider()
            OpenElsewhereRow(
                title = stringResource(R.string.settings_language_open_system),
                enabled = !following,
                onClick = {
                    context.startSettings(
                        Intent(
                            Settings.ACTION_APP_LOCALE_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        ),
                    )
                },
                modifier = Modifier.testTag("settings.language.open_system"),
            )
            if (state.studIpLanguageAvailable) {
                RowDivider()
                ToggleRow(
                    title = stringResource(R.string.settings_follow_lang_title),
                    subtitle = stringResource(R.string.settings_follow_lang_subtitle),
                    checked = state.followStudIpLanguage,
                    onCheckedChange = actions.onFollowLanguageChange,
                )
            }
        }
    }
}

/** The name of [locale]'s language in that language, capitalised: "Deutsch", "English". */
internal fun currentLanguageName(locale: Locale): String =
    locale.getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) }

/**
 * The people hidden on this device, each with a way to show them again, as
 * iOS `HiddenAuthorsView`; an empty state once nobody is hidden.
 */
@Composable
fun HiddenPeopleScreen(
    people: List<HiddenAuthor>,
    onUnhide: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsSubpage(stringResource(R.string.settings_hidden_people), onBack, modifier) {
        if (people.isEmpty()) {
            StudAppEmptyState(
                icon = Icons.Outlined.Visibility,
                title = stringResource(R.string.settings_hidden_people_empty_title),
                description = stringResource(R.string.settings_hidden_people_empty_body),
            )
            return@SettingsSubpage
        }
        SettingsGroup(title = null, footer = stringResource(R.string.settings_hidden_people_footer)) {
            people.forEachIndexed { index, person ->
                if (index > 0) RowDivider()
                HiddenPersonRow(person, onUnhide)
            }
        }
    }
}

/** The day [person] was hidden, in the language of the device. */
internal fun hiddenSince(person: HiddenAuthor): String =
    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date.from(Instant.ofEpochSecond(person.hiddenAt)))

@Composable
private fun HiddenPersonRow(person: HiddenAuthor, onUnhide: (String) -> Unit) {
    val colors = studAppColors()
    val name = person.name.ifBlank { stringResource(R.string.settings_hidden_people_unnamed) }
    val since = hiddenSince(person)
    val showAgain = stringResource(R.string.settings_hidden_people_show_a11y, name)
    Row(
        Modifier.fillMaxWidth().heightIn(min = HitTarget.minimum).padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, color = colors.onBackground)
            Text(
                stringResource(R.string.settings_hidden_people_since, since),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
        }
        OutlinedButton(
            onClick = { onUnhide(person.authorId) },
            modifier = Modifier.semantics { contentDescription = showAgain },
        ) { Text(stringResource(R.string.settings_hidden_people_show), color = colors.accentOnSoft) }
    }
}
