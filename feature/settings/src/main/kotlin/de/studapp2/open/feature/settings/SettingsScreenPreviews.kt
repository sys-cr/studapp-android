// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.settings

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import de.studapp2.open.core.domain.ExternalLink
import de.studapp2.open.core.domain.ExternalLinkType
import de.studapp2.open.core.domain.ThemePreference
import de.studapp2.open.ui.theme.StudAppTheme

private val previewInfo = SettingsInfo(
    orgName = "Sample University",
    appVersion = "1.0 (1)",
    hochschulLinks = listOf(
        ExternalLink(type = ExternalLinkType.Homepage, url = "https://example.org"),
        ExternalLink(type = ExternalLinkType.Library, url = "https://example.org/library"),
    ),
    orgSupportEmail = "support@example.org",
)

@Composable
private fun SettingsPreview(
    state: SettingsUiState = SettingsUiState(),
    info: SettingsInfo = previewInfo,
    actions: SettingsActions = SettingsActions(),
) {
    StudAppTheme {
        SettingsContent(
            state = state,
            info = info,
            actions = actions,
        )
    }
}

@Preview(name = "Default", showBackground = true, heightDp = 2000)
@Preview(name = "Dark", showBackground = true, heightDp = 2000, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large font", showBackground = true, heightDp = 3000, fontScale = 2f)
@Composable
private fun SettingsDefaultPreview() {
    SettingsPreview()
}

@Preview(name = "Empty (no org data)", showBackground = true, heightDp = 2000)
@Composable
private fun SettingsEmptyPreview() {
    SettingsPreview(info = SettingsInfo(), actions = SettingsActions())
}

@Preview(name = "Busy", showBackground = true, heightDp = 2000)
@Composable
private fun SettingsBusyPreview() {
    SettingsPreview(
        state = SettingsUiState(theme = ThemePreference.Dark, backgroundSyncEnabled = false, lowBarrierMode = true),
        info = previewInfo.copy(exportInProgress = true),
    )
}

@Preview(name = "Export error", showBackground = true)
@Composable
private fun SettingsErrorPreview() {
    SettingsPreview(info = previewInfo.copy(exportErrorVisible = true))
}
