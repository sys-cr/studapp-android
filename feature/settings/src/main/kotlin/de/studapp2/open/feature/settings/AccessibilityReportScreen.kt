// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.settings

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.text.font.FontWeight
import de.studapp2.open.feature.settings.R
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppPrimaryButton
import de.studapp2.open.ui.components.WidgetCard
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * Accessibility statement plus a one-tap channel to report an encountered
 * barrier to the institution's support ([onReportEmail]; `null` hides the
 * report card when the institution has no support address). Above the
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
    StudAppPageBackground(modifier = modifier) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = bottomBarInset()),
        ) {
            BackNavStrip(title = stringResource(R.string.settings_a11y_title), onBack = onBack)

            InfoCard(
                title = stringResource(R.string.a11y_intro_title),
                body = stringResource(R.string.a11y_intro_body),
            )
            InfoCard(
                title = stringResource(R.string.a11y_status_title),
                body = stringResource(R.string.a11y_status_body),
            )

            if (onReportEmail != null) {
                ReportCard(onReportEmail)
            }

            // Enforcement authority pointer (statutory accessibility requirement).
            WidgetCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.l, vertical = Spacing.xs),
            ) {
                Text(
                    text = stringResource(R.string.a11y_enforcement_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.onBackground,
                )
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = stringResource(R.string.a11y_enforcement_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(Spacing.xxl))
        }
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

/** Barrier report card; [onReportEmail] opens the mail to the institution's support. */
@Composable
private fun ReportCard(onReportEmail: () -> Unit) {
    val colors = studAppColors()
    WidgetCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.l, vertical = Spacing.xs),
    ) {
        Text(
            text = stringResource(R.string.a11y_report_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = colors.onBackground,
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = stringResource(R.string.a11y_report_body),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.m))
        StudAppPrimaryButton(
            text = stringResource(R.string.a11y_report_button),
            onClick = onReportEmail,
        )
    }
}
