// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.AppAttribution
import de.studapp2.open.core.domain.ExternalLink
import de.studapp2.open.core.domain.ExternalLinkSanitizer
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.domain.SupportEmailSanitizer
import de.studapp2.open.core.domain.enabledMensaProvider
import de.studapp2.open.core.domain.institutionLogoUrl
import de.studapp2.open.core.domain.primaryHost
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.HiddenAuthorRepository
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.feature.settings.SettingsScreen
import de.studapp2.open.feature.settings.SettingsViewModel
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

/**
 * Resolves the allowed "Meine Hochschule" links for the org. SessionState only
 * carries a display snapshot, so the typed fields come from the
 * [OrganizationRepository].
 */
@Composable
internal fun rememberOrgSettingsInfo(
    session: SessionState,
): OrgSettingsInfo {
    val orgRepo: OrganizationRepository = koinInject()
    // Observed rather than read once, so an updated organization record
    // reaches this screen without a restart.
    val orgs by orgRepo.getOrganizations().collectAsStateWithLifecycle(emptyList())
    val currentOrg = remember(orgs, session.orgId) { orgs.find { it.id == session.orgId } }
    return remember(currentOrg) {
        val o = currentOrg ?: return@remember OrgSettingsInfo()
        val links = ExternalLinkSanitizer.institutionLinks(
            o.externalLinks,
            o.primaryHost,
            // Only when the tile shows the mensa; otherwise the link is the way there.
            suppressMensa = o.enabledMensaProvider != null,
        )
        OrgSettingsInfo(
            links = links.listed,
            privacyPolicyUrl = links.privacyPolicyUrl,
            // Validated here, before the address can reach a mailto: intent.
            supportEmail = SupportEmailSanitizer
                .sanitized(o.supportEmail),
            userLanguageAvailable = o.userLanguageRoute != null,
            logoUrl = o.institutionLogoUrl,
        )
    }
}

/** The org-derived bits the settings screen shows: the curated institution
 *  links and the institution's support address. */
internal data class OrgSettingsInfo(
    val links: List<ExternalLink> = emptyList(),
    val supportEmail: String? = null,
    /** The institution's privacy policy; `null` hides the link. */
    val privacyPolicyUrl: String? = null,
    /** The site tells the app the profile language (discovery feature `userLanguage`). */
    val userLanguageAvailable: Boolean = false,
    /** The institution's logo, only from its own host. */
    val logoUrl: String? = null,
)

@Composable
internal fun SettingsRoute(
    session: SessionState,
    onBack: () -> Unit,
    onLogout: () -> Unit,
    orgInfo: OrgSettingsInfo = OrgSettingsInfo(),
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settingsVm: SettingsViewModel = koinViewModel()
    val privacyVm: PrivacyViewModel = koinViewModel {
        org.koin.core.parameter.parametersOf(session.orgId, session.jsonApiBaseUrl)
    }
    // People hidden on this device (report/hide in the chat and messages).
    val hiddenAuthors: HiddenAuthorRepository = koinInject()
    val hiddenPeople by remember(session.orgId) { hiddenAuthors.observe(session.orgId) }
        .collectAsStateWithLifecycle(emptyList())
    // In-progress / error state for the GDPR-export actions (mirrors iOS).
    var exportInProgress by rememberSaveable { mutableStateOf(false) }
    var exportErrorVisible by rememberSaveable { mutableStateOf(false) }
    // Pages of the PDF rendered so far, for the determinate bar under the PDF row.
    var exportProgress by remember { mutableStateOf<Float?>(null) }
    // Per-app language via the platform LocaleManager (API 33+). Empty = follow system.
    val preferences: AppPreferences = koinInject()
    val appLocales = remember(context) { PlatformAppLocales(context.applicationContext) }
    val languageFollower = remember(preferences, appLocales) { AppLanguageFollower(preferences, appLocales) }
    val currentLanguage = appLocales.current ?: "system"
    // Settings re-reads the profile (see the profile card), so the profile
    // language is read again too; the follower applies it when asked to.
    val userLanguage = rememberUserLanguageSync(session)
    LaunchedEffect(session.orgId) { userLanguage.refresh() }

    // Runs a GDPR export with a progress gate + error surfacing. [render] returns
    // success so the alert appears only on real failure (iOS export behavior).
    fun runExport(render: suspend () -> Boolean) {
        if (exportInProgress) return
        scope.launch {
            exportInProgress = true
            val ok = suspendCatching { render() }.getOrDefault(false)
            exportInProgress = false
            if (!ok) exportErrorVisible = true
        }
    }

    SettingsScreen(
        orgName = session.orgDisplayName,
        appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        viewModel = settingsVm,
        currentLanguage = currentLanguage,
        // A language picked by hand ends following the Stud.IP profile.
        onSelectLanguage = { tag -> scope.launch { languageFollower.select(tag.takeUnless { it == "system" }) } },
        studIpLanguageAvailable = orgInfo.userLanguageAvailable,
        onFollowLanguageChange = { enabled ->
            scope.launch {
                languageFollower.setFollowing(enabled)
                // Nothing stored yet (first use): read it now rather than at the next session.
                if (enabled) userLanguage.refresh()
            }
        },
        onLogout = onLogout,
        onSwitchOrg = onLogout, // returns to org picker; same effect for now
        onBack = onBack,
        // DSGVO Art. 15: render the local-data snapshot as a shareable PDF, with page progress.
        onExportPdf = {
            runExport {
                exportProgress = 0f
                try {
                    exportTextAsPdf(
                        context,
                        "studapp-data-export.pdf",
                        privacyVm.buildExportJson(),
                        onProgress = { exportProgress = it },
                    )
                } finally {
                    exportProgress = null
                }
            }
        },
        // DSGVO Art. 20: write a JSON snapshot of all local data and share it.
        onExportJson = { runExport { shareExportJson(context, privacyVm.buildExportJson()) } },
        exportInProgress = exportInProgress,
        exportProgress = exportProgress,
        exportErrorVisible = exportErrorVisible,
        onDismissExportError = { exportErrorVisible = false },
        // DSGVO Art. 17: erase cache + tokens + session → app returns to login.
        // Runs in the application scope; the root shows how it went.
        onDeleteAllData = privacyVm::deleteAllLocalData,
        onOpenUrl = { url -> context.openInDefaultBrowser(url) },
        // Barrier reports concern the app, so they go to the app's own support.
        onReportAccessibility = { reportAccessibility(context, AppAttribution.SUPPORT_EMAIL) },
        hochschulLinks = orgInfo.links,
        institutionPrivacyUrl = orgInfo.privacyPolicyUrl,
        institutionLogoUrl = orgInfo.logoUrl,
        orgSupportEmail = orgInfo.supportEmail,
        onSendSupportMail = { address, subject -> sendSupportMail(context, address, subject) },
        hiddenPeople = hiddenPeople,
        onUnhidePerson = { authorId -> scope.launch { hiddenAuthors.unhide(authorId, session.orgId) } },
        locationScheme = rememberLocationColorScheme(session.orgId),
        profileCard = {
            val profileVm: ProfileViewModel = koinViewModel {
                org.koin.core.parameter.parametersOf(session.orgId, session.jsonApiBaseUrl)
            }
            ProfileCard(
                viewModel = profileVm,
                orgName = session.orgDisplayName,
                apiBaseUrl = session.jsonApiBaseUrl,
            )
        },
        helpOverview = { onHelpBack -> HelpOverviewScreen(onBack = onHelpBack) },
        modifier = modifier,
    )
}

/**
 * Opens the mail app with a pre-filled support request.
 *
 * `address` is the institution's support address, which has already passed
 * [de.studapp2.open.core.domain.SupportEmailSanitizer]; the
 * subject is encoded so a translated string cannot break the URI structure.
 * A device without a mail app simply does nothing – there is no useful
 * fallback, and crashing over a missing mail client would be worse.
 */
private fun sendSupportMail(
    context: Context,
    address: String,
    subject: String,
) {
    runCatching {
        context.startActivity(
            Intent(
                Intent.ACTION_SENDTO,
                Uri.parse(
                    "mailto:$address?subject=" + Uri.encode(subject),
                ),
            ),
        )
    }
}

/** Opens a pre-filled accessibility-feedback mail to the institution's support [address]. */
private fun reportAccessibility(context: Context, address: String) {
    sendSupportMail(
        context,
        address,
        context.getString(R.string.support_mail_subject_accessibility),
    )
}
