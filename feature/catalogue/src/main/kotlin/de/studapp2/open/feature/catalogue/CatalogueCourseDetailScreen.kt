// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.catalogue

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.Course
import de.studapp2.open.feature.catalogue.R
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.components.htmlToPlainText
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Radius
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
    /** Title of the course's semester, shown beside the number; `null` leaves it out. */
    semesterTitle: String? = null,
) {
    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            StudAppBackButton(
                title = stringResource(R.string.catalogue_detail_back),
                contentDescription = stringResource(R.string.catalogue_detail_back_a11y),
                onClick = onBack,
                modifier = Modifier.padding(horizontal = Spacing.s, vertical = Spacing.xs),
            )
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = bottomBarInset())
                    .padding(Spacing.l),
                verticalArrangement = Arrangement.spacedBy(Spacing.l),
            ) {
                HeroCard(course, semesterTitle)
                if (isMember) {
                    // Instead of the button once the person is a member – the
                    // enrolment is settled, in Stud.IP, and the course is in
                    // their list.
                    MemberNote()
                } else {
                    JoinButton(onOpenInStudIp)
                }
                course.description?.takeIf { it.isNotBlank() }?.let { DescriptionCard(it) }
                Spacer(Modifier.height(Spacing.l))
            }
        }
    }
}

/** The grey 14 dp tile the iOS page builds its cards from. */
@Composable
private fun DetailTile(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.card))
            .background(studAppColors().backgroundSecondary)
            .padding(Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        content = content,
    )
}

/** Title, subtitle and one line with number and semester. */
@Composable
private fun HeroCard(course: Course, semesterTitle: String?) {
    val colors = studAppColors()
    DetailTile {
        Text(
            text = course.displayTitle,
            style = MaterialTheme.typography.headlineMedium,
            color = colors.onBackground,
            modifier = Modifier.semantics { heading() },
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
        course.subtitle?.takeIf { it.isNotBlank() }?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val number = course.number?.takeIf { it.isNotBlank() }
        val semester = semesterTitle?.takeIf { it.isNotBlank() }
        if (number != null || semester != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                number?.let { MetaLabel(Icons.Default.Tag, it) }
                semester?.let { MetaLabel(Icons.Default.CalendarMonth, it) }
            }
        }
    }
}

@Composable
private fun MetaLabel(icon: ImageVector, text: String) {
    val colors = studAppColors()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        Icon(icon, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(14.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
    }
}

/** Hands over to the Stud.IP enrolment, filled in the brand tone like on iOS. */
@Composable
private fun JoinButton(onClick: () -> Unit) {
    val colors = studAppColors()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = HitTarget.minimum)
            .clip(RoundedCornerShape(Radius.button))
            .background(colors.accent)
            .clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(18.dp),
        )
        Text(
            stringResource(R.string.catalogue_open_in_studip),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
        )
    }
}

@Composable
private fun DescriptionCard(raw: String) {
    val colors = studAppColors()
    DetailTile {
        Text(
            text = stringResource(R.string.catalogue_detail_description).uppercase(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurfaceVariant,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = remember(raw) { htmlToPlainText(raw) },
            style = MaterialTheme.typography.bodySmall,
            color = colors.onBackground,
        )
    }
}

/** "You take part" – the enrolment came through. */
@Composable
private fun MemberNote() {
    val colors = studAppColors()
    DetailTile {
        Row(
            Modifier.semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            Icon(
                Icons.Default.CheckCircle,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.catalogue_detail_member),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.onBackground,
            )
        }
    }
}
