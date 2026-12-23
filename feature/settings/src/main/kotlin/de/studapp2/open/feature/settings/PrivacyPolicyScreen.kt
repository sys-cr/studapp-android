// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

private const val CANONICAL_POLICY_URL = "https://studapp2.de/datenschutz.html"

/** Fill of a policy card: the accent at 5 %, as on iOS. */
private const val CARD_TINT_ALPHA = 0.05f

/**
 * Short in-app summary of the privacy policy, as on iOS: six tinted cards,
 * then the institution's own policy when app-connect provides one
 * ([institutionPrivacyUrl]) and the canonical, legally binding version at
 * studapp2.de/datenschutz.html.
 */
@Composable
fun PrivacyPolicyScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    institutionPrivacyUrl: String? = null,
    onOpenUrl: (String) -> Unit = {},
) {
    BackHandler(onBack = onBack)
    SettingsSubpage(stringResource(R.string.settings_privacy_policy), onBack, modifier) {
        PolicyCard(R.string.privacy_responsible_title, R.string.privacy_responsible_body)
        PolicyCard(R.string.privacy_notdoing_title, R.string.privacy_notdoing_body)
        PolicyCard(R.string.privacy_attestation_title, R.string.privacy_attestation_body)
        PolicyCard(R.string.privacy_local_title, R.string.privacy_local_body)
        PolicyCard(R.string.privacy_rights_title, R.string.privacy_rights_body)
        PolicyCard(R.string.privacy_canonical_title, R.string.privacy_canonical_body)
        if (institutionPrivacyUrl != null) {
            PolicyLink(stringResource(R.string.privacy_institution_link)) { onOpenUrl(institutionPrivacyUrl) }
        }
        PolicyLink(stringResource(R.string.privacy_open_full)) { onOpenUrl(CANONICAL_POLICY_URL) }
    }
}

@Composable
private fun PolicyCard(title: Int, body: Int) {
    val colors = studAppColors()
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.accent.copy(alpha = CARD_TINT_ALPHA), RoundedCornerShape(12.dp))
            .padding(Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Text(stringResource(body), style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
    }
}

/** A policy that opens in the browser: shield, label in the accent colour, "opens elsewhere". */
@Composable
private fun PolicyLink(label: String, onClick: () -> Unit) {
    val colors = studAppColors()
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = HitTarget.minimum),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Icon(Icons.Outlined.Shield, contentDescription = null, tint = colors.accent, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.accent, modifier = Modifier.weight(1f))
        TrailingMark(RowTrailing.External)
    }
}
