// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import de.studapp2.open.feature.settings.R
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.WidgetCard
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * Short in-app summary of the privacy policy. The canonical, legally binding
 * version lives at studapp2.de/datenschutz.html. The institution is the
 * controller, so its own policy is linked when app-connect provides one
 * ([institutionPrivacyUrl]); without one the link is not shown.
 */
@Composable
fun PrivacyPolicyScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    institutionPrivacyUrl: String? = null,
    onOpenUrl: (String) -> Unit = {},
) {
    BackHandler(onBack = onBack)
    StudAppPageBackground(modifier = modifier) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = bottomBarInset()),
        ) {
            BackNavStrip(title = stringResource(R.string.settings_privacy_policy), onBack = onBack)

            InfoCard(
                title = stringResource(R.string.privacy_responsible_title),
                body = stringResource(R.string.privacy_responsible_body),
            )
            InfoCard(
                title = stringResource(R.string.privacy_notdoing_title),
                body = stringResource(R.string.privacy_notdoing_body),
            )
            InfoCard(
                title = stringResource(R.string.privacy_local_title),
                body = stringResource(R.string.privacy_local_body),
            )
            InfoCard(
                title = stringResource(R.string.privacy_rights_title),
                body = stringResource(R.string.privacy_rights_body),
            )
            InfoCard(
                title = stringResource(R.string.privacy_canonical_title),
                body = stringResource(R.string.privacy_canonical_body),
            )
            if (institutionPrivacyUrl != null) {
                InstitutionPolicyLink(onClick = { onOpenUrl(institutionPrivacyUrl) })
            }

            Spacer(Modifier.height(Spacing.xxl))
        }
    }
}

@Composable
private fun InstitutionPolicyLink(onClick: () -> Unit) {
    val colors = studAppColors()
    WidgetCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.l, vertical = Spacing.xs)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Text(
            text = stringResource(R.string.privacy_institution_link),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = colors.accentStrong,
        )
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    val colors = studAppColors()
    WidgetCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.l, vertical = Spacing.xs),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = colors.onBackground,
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
    }
}
