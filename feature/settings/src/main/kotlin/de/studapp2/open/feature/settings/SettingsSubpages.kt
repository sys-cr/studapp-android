// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.settings

import android.Manifest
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import de.studapp2.open.core.domain.SessionReminderLeadTime
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/** A settings page: back strip and its groups. */
@Composable
internal fun SettingsSubpage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    StudAppPageBackground(modifier) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottomBarInset())) {
            BackNavStrip(title = title, onBack = onBack)
            Column(
                Modifier.padding(horizontal = Spacing.l),
                verticalArrangement = Arrangement.spacedBy(Spacing.l),
            ) {
                content()
                Spacer(Modifier.height(Spacing.xl))
            }
        }
    }
}

/** Background refresh and notifications about new content. */
@Composable
internal fun NotificationSettingsScreen(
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
        }
        SessionRemindersGroup(state, actions)
    }
}

/** Reminders before sessions: the switch and, when on, the lead time. */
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
        if (state.sessionRemindersRefused) {
            Text(
                stringResource(R.string.settings_reminders_refused),
                style = MaterialTheme.typography.bodySmall,
                color = studAppColors().dangerOnSurface,
                modifier = Modifier.padding(bottom = Spacing.s).testTag("settings.reminders.refused"),
            )
        }
        if (state.sessionRemindersEnabled) {
            RowDivider()
            val selected = SessionReminderLeadTime.fromMinutes(state.sessionReminderLeadMinutes)
            Column(Modifier.padding(vertical = Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(
                    stringResource(R.string.settings_reminders_lead_title),
                    style = MaterialTheme.typography.bodyLarge,
                    color = studAppColors().onBackground,
                )
                ChipRow(
                    options = SessionReminderLeadTime.entries.map {
                        it.minutes to stringResource(reminderLeadLabel(it))
                    },
                    selected = selected.minutes,
                    onSelect = actions.onSessionReminderLeadChange,
                    modifier = Modifier.testTag("settings.reminders.lead"),
                )
            }
        }
    }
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
            SettingsActionRow(
                icon = Icons.Default.Shield,
                title = stringResource(R.string.settings_privacy_policy),
                onClick = onOpenPrivacyPolicy,
                modifier = Modifier.testTag("settings.privacy.policy"),
            )
        }
    }
}

/** Whether the notification and camera permissions are granted, with a way to the system settings. */
@Composable
private fun PermissionsGroup() {
    val context = LocalContext.current
    var notifications by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf(false) }
    // Re-read on return from the system settings.
    LifecycleResumeEffect(Unit) {
        notifications = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        camera = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        onPauseOrDispose { }
    }
    SettingsGroup(
        title = stringResource(R.string.settings_permissions_header),
        footer = stringResource(R.string.settings_permissions_footer),
    ) {
        PermissionRow(
            title = stringResource(R.string.settings_permission_notifications_title),
            subtitle = stringResource(R.string.settings_permission_notifications_subtitle),
            granted = notifications,
        )
        RowDivider()
        PermissionRow(
            title = stringResource(R.string.settings_permission_camera_title),
            subtitle = stringResource(R.string.settings_permission_camera_subtitle),
            granted = camera,
        )
        RowDivider()
        SettingsActionRow(
            icon = Icons.Default.Settings,
            title = stringResource(R.string.settings_permissions_open_system),
            trailingExternal = true,
            onClick = {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    ),
                )
            },
        )
    }
}

@Composable
private fun PermissionRow(title: String, subtitle: String, granted: Boolean) {
    val colors = studAppColors()
    Row(
        Modifier.fillMaxWidth().padding(vertical = Spacing.s).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = Spacing.s)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.onBackground)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Text(
            stringResource(
                if (granted) R.string.settings_permission_allowed else R.string.settings_permission_not_allowed,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
    }
}

/**
 * App language: like the device, German or English, or as in the Stud.IP
 * profile – the last only where the site tells the app the profile language.
 */
@Composable
internal fun LanguageSettingsScreen(
    state: SettingsUiState,
    currentLanguage: String,
    onSelectLanguage: (String) -> Unit,
    actions: SettingsPreferenceActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsSubpage(stringResource(R.string.settings_section_language), onBack, modifier) {
        SettingsGroup(
            title = stringResource(R.string.settings_section_language),
            footer = stringResource(R.string.settings_language_footer),
        ) {
            Column(Modifier.padding(vertical = Spacing.s)) {
                LanguageSelector(selected = currentLanguage, onSelect = onSelectLanguage)
            }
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
