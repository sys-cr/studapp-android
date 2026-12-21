// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.catalogue

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.Course
import de.studapp2.open.feature.catalogue.R
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.WidgetCard
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.components.htmlToPlainText
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * Read-only detail for a catalogue search/browse result. The user is not
 * enrolled, so this surfaces only the publicly readable attributes – title,
 * number, subtitle, description – plus an explicit "In Stud.IP öffnen" button
 * that hands over to the Stud.IP web enrolment flow.
 *
 * It deliberately does **not** reuse the enrolled course detail: that loads
 * events, announcements and files the catalogue user is unauthorised to fetch
 * (they would 403). This is a direct port of the iOS `CatalogueCourseDetailView`.
 */
@Composable
fun CatalogueCourseDetailScreen(
    course: Course,
    onBack: () -> Unit,
    onOpenInStudIp: () -> Unit,
    modifier: Modifier = Modifier,
    isMember: Boolean = false,
) {
    val colors = studAppColors()
    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            StudAppBackButton(
                title = stringResource(R.string.catalogue_detail_back),
                contentDescription = stringResource(R.string.catalogue_detail_back),
                onClick = onBack,
                modifier = Modifier.padding(horizontal = Spacing.s, vertical = Spacing.xs),
            )
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = bottomBarInset())
                    .padding(Spacing.l),
            ) {
                Text(
                    text = course.displayTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onBackground,
                    modifier = Modifier.semantics { heading() },
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                course.subtitle?.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
                course.number?.takeIf { it.isNotBlank() }?.let {
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(Spacing.l))

                if (isMember) {
                    // Instead of the button once the person is a member – the
                    // enrolment is settled, in Stud.IP, and the course is in
                    // their list.
                    MemberNote()
                } else {
                    Button(
                        onClick = onOpenInStudIp,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                    ) {
                        Icon(
                            Icons.Default.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.size(Spacing.s))
                        Text(stringResource(R.string.catalogue_open_in_studip))
                    }
                }

                course.description?.takeIf { it.isNotBlank() }?.let { raw ->
                    Spacer(Modifier.height(Spacing.l))
                    WidgetCard(Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.catalogue_detail_description),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.onBackground,
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            text = remember(raw) { htmlToPlainText(raw) },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onBackground,
                        )
                    }
                }

                Spacer(Modifier.height(Spacing.xxl))
            }
        }
    }
}

/** "You take part" – the enrolment came through. */
@Composable
private fun MemberNote() {
    val colors = studAppColors()
    WidgetCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Default.CheckCircle,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.size(Spacing.s))
            Text(
                text = stringResource(R.string.catalogue_detail_member),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onBackground,
            )
        }
    }
}
