// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Person
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import de.studapp2.open.core.domain.AppAttribution

/**
 * Settings › About: version, author, the project website (opens in the
 * browser), the licence (opens the bundled licence texts) and the
 * third-party components with their licences. The
 * footer completes the Appropriate Legal Notices: author and copyright, the
 * licence with its additional terms, the right to convey and the absence of
 * warranty. The additional terms under GPL-3.0 section 7 require these
 * notices to keep the author attribution and the licence notice; the values
 * come from [AppAttribution].
 */
@Composable
fun SettingsAboutSection(
    appVersion: String,
    onOpenUrl: (String) -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenThirdPartyNotices: () -> Unit = onOpenLicenses,
) {
    // Website opened from the app: marker plus the app's language, so the
    // site can show its donation prompt in the right language.
    val websiteUrl = AppAttribution.websiteFromApp(
        english = LocalConfiguration.current.locales[0].language == "en",
    )
    SettingsGroup(
        title = stringResource(R.string.settings_section_about),
        footer = stringResource(
            R.string.settings_about_footer,
            AppAttribution.AUTHOR,
            AppAttribution.COPYRIGHT_YEAR,
        ),
    ) {
        InfoRow(
            icon = Icons.Default.Info,
            title = stringResource(R.string.settings_version),
            value = appVersion,
        )
        RowDivider()
        InfoRow(
            icon = Icons.Default.Person,
            title = stringResource(R.string.settings_author),
            value = AppAttribution.AUTHOR,
        )
        RowDivider()
        SettingsActionRow(
            icon = Icons.Default.Language,
            title = stringResource(R.string.settings_website),
            subtitle = AppAttribution.WEBSITE_URL.removePrefix("https://"),
            trailingExternal = true,
            // Opens with the from=app marker so the site can show its
            // donation prompt; the subtitle still shows the clean host.
            onClick = { onOpenUrl(websiteUrl) },
        )
        RowDivider()
        SettingsActionRow(
            icon = Icons.Default.Gavel,
            title = stringResource(R.string.settings_license),
            subtitle = stringResource(R.string.settings_license_value, AppAttribution.LICENSE_ID),
            onClick = onOpenLicenses,
        )
        RowDivider()
        SettingsActionRow(
            icon = Icons.AutoMirrored.Filled.LibraryBooks,
            title = stringResource(R.string.settings_third_party),
            subtitle = stringResource(R.string.settings_third_party_value),
            onClick = onOpenThirdPartyNotices,
        )
    }
}
