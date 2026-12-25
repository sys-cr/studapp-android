// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import de.studapp2.open.core.domain.AppAttribution

/**
 * Settings › About: version, author, the project website (opens in the
 * browser) and the licence (opens the bundled licence texts, the
 * third-party components among them), as on iOS. The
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
) {
    val websiteUrl = websiteUrlFromApp()
    SettingsGroup(
        title = stringResource(R.string.settings_section_about),
        footer = stringResource(
            R.string.settings_about_footer,
            AppAttribution.AUTHOR,
            AppAttribution.COPYRIGHT_YEAR,
        ),
    ) {
        SettingsValueRow(title = stringResource(R.string.settings_version), value = appVersion)
        RowDivider()
        SettingsValueRow(title = stringResource(R.string.settings_author), value = AppAttribution.AUTHOR)
        RowDivider()
        SettingsLinkRow(
            icon = null,
            title = stringResource(R.string.settings_website),
            subtitle = AppAttribution.WEBSITE_URL.removePrefix("https://"),
            trailing = RowTrailing.External,
            // Opens with the from=app marker so the site can show its
            // donation prompt; the subtitle still shows the clean host.
            onClick = { onOpenUrl(websiteUrl) },
        )
        RowDivider()
        // The third-party notices are one of the licence texts, as on iOS.
        SettingsLinkRow(
            icon = null,
            title = stringResource(R.string.settings_license),
            subtitle = stringResource(R.string.settings_license_value, AppAttribution.LICENSE_ID),
            onClick = onOpenLicenses,
        )
    }
}

/**
 * Website opened from the app: marker plus the app's language, so the site
 * can show its donation prompt in the right language.
 */
@Composable
internal fun websiteUrlFromApp(): String = AppAttribution.websiteFromApp(
    english = LocalConfiguration.current.locales[0].language == "en",
)
