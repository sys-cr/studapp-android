// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.settings

import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Accessible
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.BackHand
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.AppAttribution
import de.studapp2.open.core.domain.ExternalLink
import de.studapp2.open.core.domain.ExternalLinkType
import de.studapp2.open.core.domain.HiddenAuthor
import de.studapp2.open.core.domain.SessionReminderLeadTime
import de.studapp2.open.core.domain.ThemePreference
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppIconTileSource
import de.studapp2.open.ui.components.StudAppInstitutionLogo
import de.studapp2.open.ui.components.StudAppMainNavBar
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppSectionHeading
import de.studapp2.open.ui.components.StudAppTargetTile
import de.studapp2.open.ui.components.StudAppTileGrid
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.StudAppColorScheme
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

private const val IMPRINT_URL = "https://studapp2.de/impressum.html"

/** Pages reached from the settings root. */
internal enum class SettingsSubScreen {
    PrivacyPolicy,
    Accessibility,
    Appearance,
    Notifications,
    Privacy,
    Language,
    Help,
    Licenses,
    HiddenPeople,
}

/**
 * Settings, ordered like the iOS app: profile, the settings pages with a
 * short summary each, quick access (the university's tiles, then the app's),
 * legal & data (with the hidden people), account, and About with the
 * attribution. Persists every switch
 * through [SettingsViewModel]; the pages render in place with their own back
 * handling.
 */
@Composable
fun SettingsScreen(
    orgName: String = "",
    appVersion: String = "",
    viewModel: SettingsViewModel? = null,
    onLogout: () -> Unit = {},
    onSwitchOrg: () -> Unit = {},
    onBack: () -> Unit = {},
    currentLanguage: String = "system",
    onExportPdf: () -> Unit = {},
    onExportJson: () -> Unit = {},
    exportInProgress: Boolean = false,
    /** Share of the PDF export's pages rendered, from 0 to 1; `null` while no PDF is being made. */
    exportProgress: Float? = null,
    exportErrorVisible: Boolean = false,
    onDismissExportError: () -> Unit = {},
    onDeleteAllData: () -> Unit = {},
    onOpenUrl: (String) -> Unit = {},
    /** Opens a barrier report to the institution's support; `null` hides the report action. */
    onReportAccessibility: (() -> Unit)? = null,
    /** The institution's privacy policy from app-connect; `null` hides the link. */
    institutionPrivacyUrl: String? = null,
    /** The institution's logo, cleared for its own host; `null` keeps the institution symbol. */
    institutionLogoUrl: String? = null,
    hochschulLinks: List<ExternalLink> = emptyList(),
    /** Validated support address of the institution's e-learning / Stud.IP
     *  service; `null` hides the support tile. */
    orgSupportEmail: String? = null,
    /** Opens the mail app with (address, subject). */
    onSendSupportMail: (String, String) -> Unit = { _, _ -> },
    /** People hidden on this device; the group only appears when there are some. */
    hiddenPeople: List<HiddenAuthor> = emptyList(),
    /** Shows the person with this id again. */
    onUnhidePerson: (String) -> Unit = {},
    /** The site's own colour scheme, when its discovery names an accent colour. */
    locationScheme: StudAppColorScheme? = null,
    /** The signed-in person, shown at the top. */
    profileCard: @Composable () -> Unit = {},
    /** Every in-app help topic; `null` hides the help tile. */
    helpOverview: (@Composable (onBack: () -> Unit) -> Unit)? = null,
    /** Whether the site tells the app its profile language; `false` hides the switch to follow it. */
    studIpLanguageAvailable: Boolean = false,
    /** Stores and applies the switch to follow the Stud.IP language; `null` only stores it. */
    onFollowLanguageChange: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var subScreen by rememberSaveable { mutableStateOf<SettingsSubScreen?>(null) }
    // The page a sub-page was opened from, when that was not the root: back
    // from the privacy policy opened on the privacy page returns there.
    var parentScreen by rememberSaveable { mutableStateOf<SettingsSubScreen?>(null) }
    val state = (viewModel?.uiState?.collectAsStateWithLifecycle()?.value ?: SettingsUiState())
        .withSystemPermission(rememberNotificationsAllowed())
        .copy(studIpLanguageAvailable = studIpLanguageAvailable)
    val preferences = rememberPreferenceActions(viewModel, onFollowLanguageChange)
    val back = {
        subScreen = parentScreen
        parentScreen = null
    }
    if (subScreen != null) BackHandler(onBack = back)

    val page = subScreen
    if (page != null) {
        SettingsSubScreenContent(
            page = page,
            state = state,
            preferences = preferences,
            locationScheme = locationScheme,
            onReportAccessibility = onReportAccessibility,
            institutionPrivacyUrl = institutionPrivacyUrl,
            onOpenUrl = onOpenUrl,
            helpOverview = helpOverview,
            hiddenPeople = hiddenPeople,
            onUnhidePerson = onUnhidePerson,
            onOpenPrivacyPolicy = {
                parentScreen = page
                subScreen = SettingsSubScreen.PrivacyPolicy
            },
            onBack = back,
            modifier = modifier,
        )
        return
    }
    SettingsContent(
        state = state,
        info = SettingsInfo(
            orgName = orgName,
            appVersion = appVersion,
            currentLanguage = currentLanguage,
            hochschulLinks = hochschulLinks,
            orgSupportEmail = orgSupportEmail,
            exportInProgress = exportInProgress,
            exportProgress = exportProgress,
            exportErrorVisible = exportErrorVisible,
            hiddenPeople = hiddenPeople,
            locationScheme = locationScheme,
            hasHelp = helpOverview != null,
            institutionLogoUrl = institutionLogoUrl,
        ),
        actions = SettingsActions(
            onLogout = onLogout,
            onSwitchOrg = onSwitchOrg,
            onBack = onBack,
            data = SettingsDataActions(
                onExportPdf = onExportPdf,
                onExportJson = onExportJson,
                onDismissExportError = onDismissExportError,
                onDeleteAllData = onDeleteAllData,
                onUnhidePerson = onUnhidePerson,
            ),
            onOpenUrl = onOpenUrl,
            onSendSupportMail = onSendSupportMail,
            onOpenPage = { subScreen = it.toSubScreen() },
        ),
        profileCard = profileCard,
        modifier = modifier,
    )
}

/** Read-only inputs of the settings root that do not come from [SettingsUiState]. */
data class SettingsInfo(
    val orgName: String = "",
    val appVersion: String = "",
    val currentLanguage: String = "system",
    val hochschulLinks: List<ExternalLink> = emptyList(),
    val orgSupportEmail: String? = null,
    val exportInProgress: Boolean = false,
    val exportProgress: Float? = null,
    val exportErrorVisible: Boolean = false,
    val hiddenPeople: List<HiddenAuthor> = emptyList(),
    val locationScheme: StudAppColorScheme? = null,
    val hasHelp: Boolean = false,
    /** The institution's logo for the account row; `null` keeps the institution symbol. */
    val institutionLogoUrl: String? = null,
)

/** Local-data callbacks of the settings root. */
data class SettingsDataActions(
    val onExportPdf: () -> Unit = {},
    val onExportJson: () -> Unit = {},
    val onDismissExportError: () -> Unit = {},
    val onDeleteAllData: () -> Unit = {},
    val onUnhidePerson: (String) -> Unit = {},
)

/** A page the settings root links to. */
enum class SettingsPage {
    Appearance,
    Notifications,
    Privacy,
    Language,
    PrivacyPolicy,
    Accessibility,
    Help,
    Licenses,
    HiddenPeople,
}

internal fun SettingsPage.toSubScreen(): SettingsSubScreen = when (this) {
    SettingsPage.Appearance -> SettingsSubScreen.Appearance
    SettingsPage.Notifications -> SettingsSubScreen.Notifications
    SettingsPage.Privacy -> SettingsSubScreen.Privacy
    SettingsPage.Language -> SettingsSubScreen.Language
    SettingsPage.PrivacyPolicy -> SettingsSubScreen.PrivacyPolicy
    SettingsPage.Accessibility -> SettingsSubScreen.Accessibility
    SettingsPage.Help -> SettingsSubScreen.Help
    SettingsPage.Licenses -> SettingsSubScreen.Licenses
    SettingsPage.HiddenPeople -> SettingsSubScreen.HiddenPeople
}

/** Navigation and account callbacks of the settings root. */
data class SettingsActions(
    val onLogout: () -> Unit = {},
    val onSwitchOrg: () -> Unit = {},
    val onBack: () -> Unit = {},
    val data: SettingsDataActions = SettingsDataActions(),
    val onOpenUrl: (String) -> Unit = {},
    val onSendSupportMail: (String, String) -> Unit = { _, _ -> },
    val onOpenPage: (SettingsPage) -> Unit = {},
)

/** Preference switches and pickers of the settings pages. */
data class SettingsPreferenceActions(
    val onThemeChange: (ThemePreference) -> Unit = {},
    val onColorSchemeChange: (String) -> Unit = {},
    val onLowBarrierChange: (Boolean) -> Unit = {},
    val onFollowLanguageChange: (Boolean) -> Unit = {},
    val onBackgroundSyncChange: (Boolean) -> Unit = {},
    val onNotificationsChange: (Boolean) -> Unit = {},
    /** Turns reminders before sessions on (asking for the permission) or off. */
    val onSessionRemindersChange: (Boolean) -> Unit = {},
    val onSessionReminderLeadChange: (Int) -> Unit = {},
)

@Composable
private fun rememberPreferenceActions(
    viewModel: SettingsViewModel?,
    onFollowLanguageChange: ((Boolean) -> Unit)?,
): SettingsPreferenceActions {
    val requestNotifications = rememberNotificationRequest { granted, requested ->
        viewModel?.setNotifications(granted, requested)
    }
    val requestReminders = rememberNotificationRequest { granted, requested ->
        viewModel?.setSessionReminders(granted, requested)
    }
    val storeFollowLanguage: (Boolean) -> Unit = { viewModel?.setFollowLanguage(it) }
    return SettingsPreferenceActions(
        onThemeChange = { viewModel?.setTheme(it) },
        onColorSchemeChange = { viewModel?.setColorScheme(it) },
        onLowBarrierChange = { viewModel?.setLowBarrierMode(it) },
        onFollowLanguageChange = onFollowLanguageChange ?: storeFollowLanguage,
        onBackgroundSyncChange = { viewModel?.setBackgroundSync(it) },
        onNotificationsChange = requestNotifications,
        onSessionRemindersChange = requestReminders,
        onSessionReminderLeadChange = { viewModel?.setSessionReminderLead(it) },
    )
}

/** Stateless settings root: every group plus the confirmation dialogs. */
@Composable
fun SettingsContent(
    state: SettingsUiState,
    info: SettingsInfo,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
    profileCard: @Composable () -> Unit = {},
) {
    var showSwitchOrgDialog by rememberSaveable { mutableStateOf(false) }
    var showLogoutDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }

    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottomBarInset())) {
            StudAppMainNavBar(
                title = stringResource(R.string.settings_title),
                leading = {
                    StudAppBackButton(
                        title = stringResource(R.string.settings_close),
                        contentDescription = stringResource(R.string.settings_close_a11y),
                        onClick = actions.onBack,
                    )
                },
            )
            Column(
                Modifier.padding(horizontal = Spacing.l, vertical = Spacing.m),
                verticalArrangement = Arrangement.spacedBy(Spacing.l),
            ) {
                profileCard()
                SettingsPages(state, info, actions.onOpenPage)
                QuickAccess(info, actions)
                LegalAndData(info, actions, onDelete = { showDeleteDialog = true })
                AccountGroup(
                    info = info,
                    onSwitchOrg = { showSwitchOrgDialog = true },
                    onLogout = { showLogoutDialog = true },
                )
                // Appropriate Legal Notices: the additional terms keep the attribution
                // and the licence notice here; wording and place are free.
                SettingsAboutSection(
                    appVersion = info.appVersion,
                    onOpenUrl = actions.onOpenUrl,
                    onOpenLicenses = { actions.onOpenPage(SettingsPage.Licenses) },
                )
                Spacer(Modifier.height(Spacing.xl))
            }
        }
    }

    SettingsDialogs(
        showSwitchOrg = showSwitchOrgDialog,
        showLogout = showLogoutDialog,
        showDelete = showDeleteDialog,
        exportErrorVisible = info.exportErrorVisible,
        actions = actions,
        onDismiss = {
            showSwitchOrgDialog = false
            showLogoutDialog = false
            showDeleteDialog = false
        },
    )
}

/** One quick-access tile. */
private data class QuickTile(val title: String, val icon: ImageVector, val id: String, val onClick: () -> Unit)

/**
 * Quick access, ordered like iOS: first the university's tiles, the ones
 * needed most often at the top, then the app's.
 */
@Composable
private fun QuickAccess(info: SettingsInfo, actions: SettingsActions) {
    val tiles = institutionTiles(info, actions) + appTiles(info, actions)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        StudAppSectionHeading(stringResource(R.string.settings_quick_header))
        val openLabel = stringResource(UiR.string.ui_a11y_open)
        StudAppTileGrid(tiles) { tile, tileModifier ->
            StudAppTargetTile(
                title = tile.title,
                symbol = StudAppIconTileSource.Vector(tile.icon),
                modifier = tileModifier
                    .clickable(onClickLabel = openLabel, role = Role.Button, onClick = tile.onClick)
                    .testTag("settings.quick.${tile.id}"),
            )
        }
        SettingsNote(stringResource(R.string.settings_support_footer))
    }
}

/** The university's links and its support address, by how often they are likely to be needed. */
@Composable
private fun institutionTiles(info: SettingsInfo, actions: SettingsActions): List<QuickTile> {
    val subject = stringResource(R.string.support_mail_subject_org)
    val support = info.orgSupportEmail?.let { address ->
        QuickTile(
            stringResource(R.string.settings_quick_org_support),
            Icons.Outlined.AccountBalance,
            "org_support",
        ) { actions.onSendSupportMail(address, subject) }
    }
    return linkTiles(QUICK_LINKS_BEFORE_SUPPORT, info, actions) +
        listOfNotNull(support) +
        linkTiles(QUICK_LINKS_AFTER_SUPPORT, info, actions)
}

/** The university's links of these types, in the order of [types]. */
@Composable
private fun linkTiles(
    types: List<ExternalLinkType>,
    info: SettingsInfo,
    actions: SettingsActions,
): List<QuickTile> = types
    .flatMap { type -> info.hochschulLinks.filter { it.type == type } }
    .map { link ->
        val title = link.label?.takeIf { it.isNotBlank() } ?: stringResource(link.type.defaultLabelRes())
        QuickTile(title, link.type.settingsIcon(), "link.${link.type.name}") { actions.onOpenUrl(link.url) }
    }

/** The app's help topics, its own support and its website. */
@Composable
private fun appTiles(info: SettingsInfo, actions: SettingsActions): List<QuickTile> {
    val subject = stringResource(R.string.support_mail_subject_app)
    val websiteUrl = websiteUrlFromApp()
    val help = QuickTile(
        stringResource(R.string.settings_quick_help),
        Icons.AutoMirrored.Outlined.HelpOutline,
        "help",
    ) { actions.onOpenPage(SettingsPage.Help) }
    return listOfNotNull(
        help.takeIf { info.hasHelp },
        // Questions about the app itself go to its maintainers, on every site.
        QuickTile(stringResource(R.string.settings_quick_app_support), Icons.Outlined.Smartphone, "app_support") {
            actions.onSendSupportMail(AppAttribution.SUPPORT_EMAIL, subject)
        },
        QuickTile(stringResource(R.string.settings_quick_app_website), Icons.Outlined.Explore, "app_website") {
            actions.onOpenUrl(websiteUrl)
        },
    )
}

/** The four settings pages, each with a short summary of its state. */
@Composable
private fun SettingsPages(state: SettingsUiState, info: SettingsInfo, onOpen: (SettingsPage) -> Unit) {
    SettingsGroup(title = stringResource(R.string.settings_section_settings)) {
        val schemeId = StudAppColorScheme.resolve(state.colorSchemeId, info.locationScheme).id
        SettingsLinkRow(
            icon = Icons.Outlined.Contrast,
            title = stringResource(R.string.settings_section_appearance),
            subtitle = stringResource(themeLabel(state.theme)) + " · " +
                stringResource(schemeNameRes(schemeId)),
            onClick = { onOpen(SettingsPage.Appearance) },
            modifier = Modifier.testTag("settings.page.appearance"),
        )
        RowDivider()
        SettingsLinkRow(
            icon = Icons.Outlined.Notifications,
            title = stringResource(R.string.settings_notifications_page),
            subtitle = notificationsSummary(state),
            onClick = { onOpen(SettingsPage.Notifications) },
            modifier = Modifier.testTag("settings.page.notifications"),
        )
        RowDivider()
        SettingsLinkRow(
            icon = Icons.Outlined.BackHand,
            title = stringResource(R.string.settings_section_privacy),
            subtitle = stringResource(R.string.settings_privacy_summary),
            onClick = { onOpen(SettingsPage.Privacy) },
            modifier = Modifier.testTag("settings.page.privacy"),
        )
        RowDivider()
        SettingsLinkRow(
            icon = Icons.Outlined.Language,
            title = stringResource(R.string.settings_section_language),
            subtitle = stringResource(languageSummary(state, info.currentLanguage)),
            onClick = { onOpen(SettingsPage.Language) },
            modifier = Modifier.testTag("settings.page.language"),
        )
    }
}

/**
 * Privacy policy, imprint and accessibility, then the GDPR export, the
 * hidden people (only when there are some) and "delete all".
 */
@Composable
private fun LegalAndData(info: SettingsInfo, actions: SettingsActions, onDelete: () -> Unit) {
    SettingsGroup(
        title = stringResource(R.string.settings_legal_data_header),
        footer = stringResource(R.string.settings_delete_footer),
    ) {
        SettingsLinkRow(
            icon = Icons.Outlined.Shield,
            title = stringResource(R.string.settings_privacy_policy),
            onClick = { actions.onOpenPage(SettingsPage.PrivacyPolicy) },
        )
        RowDivider()
        // The imprint of the project website; like iOS a plain row that opens the browser.
        SettingsLinkRow(
            icon = Icons.Outlined.Info,
            title = stringResource(R.string.settings_imprint),
            onClick = { actions.onOpenUrl(IMPRINT_URL) },
        )
        RowDivider()
        SettingsLinkRow(
            icon = Icons.Outlined.Accessible,
            title = stringResource(R.string.settings_report_a11y),
            subtitle = stringResource(R.string.settings_a11y_subtitle),
            onClick = { actions.onOpenPage(SettingsPage.Accessibility) },
        )
        RowDivider()
        DataRows(info, actions, onDelete)
    }
}

/** The person's data in natural order: export first (Art. 15 + 20), then delete (Art. 17). */
@Composable
private fun DataRows(info: SettingsInfo, actions: SettingsActions, onDelete: () -> Unit) {
    SettingsLinkRow(
        icon = Icons.Outlined.Description,
        title = stringResource(R.string.settings_export_pdf),
        subtitle = stringResource(R.string.settings_export_pdf_subtitle),
        trailing = RowTrailing.None,
        busy = info.exportInProgress,
        enabled = !info.exportInProgress,
        progress = info.exportProgress,
        onClick = actions.data.onExportPdf,
    )
    RowDivider()
    SettingsLinkRow(
        icon = Icons.Outlined.DataObject,
        title = stringResource(R.string.settings_export_json),
        subtitle = stringResource(R.string.settings_export_json_subtitle),
        trailing = RowTrailing.None,
        busy = info.exportInProgress,
        enabled = !info.exportInProgress,
        onClick = actions.data.onExportJson,
    )
    // Undo for "Hide person" in Blubber, the forum and messages; only there once someone is hidden.
    if (info.hiddenPeople.isNotEmpty()) {
        RowDivider()
        SettingsLinkRow(
            icon = Icons.Outlined.VisibilityOff,
            title = stringResource(R.string.settings_hidden_people),
            subtitle = info.hiddenPeople.size.toString(),
            onClick = { actions.onOpenPage(SettingsPage.HiddenPeople) },
            modifier = Modifier.testTag("settings.page.hidden_people"),
        )
    }
    RowDivider()
    SettingsDangerRow(
        icon = Icons.Outlined.Delete,
        title = stringResource(R.string.settings_delete_data),
        onClick = onDelete,
    )
}

/** Switch institution (with its logo) and sign out. */
@Composable
private fun AccountGroup(info: SettingsInfo, onSwitchOrg: () -> Unit, onLogout: () -> Unit) {
    val colors = studAppColors()
    SettingsGroup(
        title = stringResource(R.string.settings_section_account),
        footer = stringResource(R.string.settings_logout_footer),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onSwitchOrg)
                .heightIn(min = HitTarget.minimum),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            StudAppInstitutionLogo(logoUrl = info.institutionLogoUrl, size = 22.dp, tint = colors.onBackground)
            Text(
                stringResource(R.string.settings_switch_org),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onBackground,
                modifier = Modifier.weight(1f),
            )
            TrailingMark(RowTrailing.Chevron)
        }
        RowDivider()
        SettingsDangerRow(
            icon = Icons.AutoMirrored.Outlined.Logout,
            title = stringResource(R.string.settings_logout),
            onClick = onLogout,
        )
    }
}

@Composable
private fun SettingsDialogs(
    showSwitchOrg: Boolean,
    showLogout: Boolean,
    showDelete: Boolean,
    exportErrorVisible: Boolean,
    actions: SettingsActions,
    onDismiss: () -> Unit,
) {
    if (showSwitchOrg) {
        ConfirmDialog(
            title = stringResource(R.string.settings_switch_org_dialog_title),
            body = stringResource(R.string.settings_switch_org_dialog_body),
            confirm = stringResource(R.string.settings_switch_org_dialog_confirm),
            onConfirm = {
                onDismiss()
                actions.onSwitchOrg()
            },
            onDismiss = onDismiss,
        )
    }
    if (showLogout) {
        ConfirmDialog(
            title = stringResource(R.string.settings_logout_dialog_title),
            body = stringResource(R.string.settings_logout_dialog_body),
            confirm = stringResource(R.string.settings_logout),
            onConfirm = {
                onDismiss()
                actions.onLogout()
            },
            onDismiss = onDismiss,
        )
    }
    if (showDelete) {
        ConfirmDialog(
            title = stringResource(R.string.settings_delete_dialog_title),
            body = stringResource(R.string.settings_delete_dialog_body),
            confirm = stringResource(R.string.settings_delete_dialog_confirm),
            onConfirm = {
                onDismiss()
                actions.data.onDeleteAllData()
            },
            onDismiss = onDismiss,
        )
    }
    if (exportErrorVisible) {
        AlertDialog(
            onDismissRequest = actions.data.onDismissExportError,
            title = { Text(stringResource(R.string.settings_export_error_title)) },
            text = { Text(stringResource(R.string.settings_export_error_body)) },
            confirmButton = {
                TextButton(onClick = actions.data.onDismissExportError) {
                    Text(stringResource(R.string.settings_export_error_ok))
                }
            },
        )
    }
}

/**
 * POST_NOTIFICATIONS is a runtime permission from API 33+. Enabling a switch
 * that posts notifications requests it and stores `true` only when granted; a
 * denial keeps the switch off (mirrors the iOS permission flow).
 */
@Composable
private fun rememberNotificationRequest(store: (enabled: Boolean, requested: Boolean) -> Unit): (Boolean) -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { store(it, true) }
    return { enable ->
        when {
            !enable -> store(false, false)
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED -> store(true, true)
            else -> launcher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

internal fun themeLabel(theme: ThemePreference): Int = when (theme) {
    ThemePreference.System -> R.string.settings_theme_system
    ThemePreference.Light -> R.string.settings_theme_light
    ThemePreference.Dark -> R.string.settings_theme_dark
}

internal fun languageSummary(state: SettingsUiState, current: String): Int = when {
    state.followStudIpLanguage && state.studIpLanguageAvailable -> R.string.settings_language_summary_studip
    current == "de" -> R.string.settings_lang_de
    current == "en" -> R.string.settings_lang_en
    else -> R.string.settings_language_summary_system
}

private fun onOff(flag: Boolean, on: Int, off: Int): Int = if (flag) on else off

@Composable
private fun SettingsSubScreenContent(
    page: SettingsSubScreen,
    state: SettingsUiState,
    preferences: SettingsPreferenceActions,
    locationScheme: StudAppColorScheme?,
    onReportAccessibility: (() -> Unit)?,
    institutionPrivacyUrl: String?,
    onOpenUrl: (String) -> Unit,
    helpOverview: (@Composable (onBack: () -> Unit) -> Unit)?,
    hiddenPeople: List<HiddenAuthor>,
    onUnhidePerson: (String) -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier,
) {
    when (page) {
        SettingsSubScreen.PrivacyPolicy -> PrivacyPolicyScreen(
            onBack = onBack,
            institutionPrivacyUrl = institutionPrivacyUrl,
            onOpenUrl = onOpenUrl,
            modifier = modifier,
        )
        SettingsSubScreen.Accessibility ->
            AccessibilityReportScreen(onReportEmail = onReportAccessibility, onBack = onBack, modifier = modifier)
        SettingsSubScreen.Appearance ->
            AppearanceSettingsScreen(state, locationScheme, preferences, onBack = onBack, modifier = modifier)
        SettingsSubScreen.Notifications ->
            NotificationSettingsScreen(state, preferences, onBack = onBack, modifier = modifier)
        SettingsSubScreen.Privacy -> PrivacySettingsScreen(
            onBack = onBack,
            modifier = modifier,
            onOpenPrivacyPolicy = onOpenPrivacyPolicy,
        )
        SettingsSubScreen.Language -> LanguageSettingsScreen(
            state = state,
            actions = preferences,
            onBack = onBack,
            modifier = modifier,
        )
        SettingsSubScreen.Help -> helpOverview?.invoke(onBack)
        SettingsSubScreen.Licenses -> LicenseScreen(onBack = onBack, modifier = modifier)
        SettingsSubScreen.HiddenPeople -> HiddenPeopleScreen(
            people = hiddenPeople,
            onUnhide = onUnhidePerson,
            onBack = onBack,
            modifier = modifier,
        )
    }
}

/** "Notifications on · 30 minutes before". */
@Composable
private fun notificationsSummary(state: SettingsUiState): String {
    val files = stringResource(
        onOff(
            state.notificationsEnabled,
            R.string.settings_notifications_summary_on,
            R.string.settings_notifications_summary_off,
        ),
    )
    if (!state.sessionRemindersEnabled) return files
    val lead = SessionReminderLeadTime.fromMinutes(state.sessionReminderLeadMinutes)
    return files + " · " + stringResource(reminderLeadLabel(lead))
}
