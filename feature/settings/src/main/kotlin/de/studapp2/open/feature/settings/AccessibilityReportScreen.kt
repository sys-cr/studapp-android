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
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/** Fill of the report button: the accent at 10 %, as on iOS. */
private const val BUTTON_TINT_ALPHA = 0.10f

/**
 * Accessibility statement plus a one-tap channel to report an encountered
 * barrier to the app's support ([onReportEmail]; `null` hides the report
 * button), laid out as on iOS. Above the
 * WCAG 2.2 AA baseline the app also offers a low-barrier mode.
 */
@Composable
fun AccessibilityReportScreen(
    onReportEmail: (() -> Unit)?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val colors = studAppColors()
    SettingsSubpage(stringResource(R.string.settings_a11y_title), onBack, modifier) {
        StatementSection(
            title = R.string.a11y_intro_title,
            body = R.string.a11y_intro_body,
            titleStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        )
        StatementSection(R.string.a11y_status_title, R.string.a11y_status_body)
        StatementSection(R.string.a11y_report_title, R.string.a11y_report_body) {
            if (onReportEmail != null) ReportButton(onReportEmail)
        }
        // Enforcement authority pointer (statutory accessibility requirement).
        StatementSection(
            title = R.string.a11y_enforcement_title,
            body = R.string.a11y_enforcement_body,
            bodyStyle = MaterialTheme.typography.labelMedium,
            bodyColor = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatementSection(
    title: Int,
    body: Int,
    titleStyle: TextStyle = MaterialTheme.typography.titleLarge,
    bodyStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    bodyColor: Color = studAppColors().onBackground,
    extra: @Composable () -> Unit = {},
) {
    val colors = studAppColors()
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(
            stringResource(title),
            style = titleStyle,
            color = colors.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Text(stringResource(body), style = bodyStyle, color = bodyColor)
        extra()
    }
}

/** Mail to the app's support, as the iOS tinted link button. */
@Composable
private fun ReportButton(onClick: () -> Unit) {
    val colors = studAppColors()
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.accent.copy(alpha = BUTTON_TINT_ALPHA), RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = HitTarget.minimum)
            .padding(horizontal = Spacing.m, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Icon(
            Icons.Outlined.MarkEmailUnread,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(20.dp),
        )
        Text(
            stringResource(R.string.a11y_report_button),
            style = MaterialTheme.typography.bodyLarge,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.accent,
            modifier = Modifier.weight(1f),
        )
        TrailingMark(RowTrailing.External)
    }
}
