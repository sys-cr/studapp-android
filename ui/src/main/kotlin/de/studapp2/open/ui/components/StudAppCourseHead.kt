// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.EventPlace
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.hyphenated
import de.studapp2.open.ui.theme.isLargeTextScale
import de.studapp2.open.ui.theme.studAppColors

/**
 * The head of a course page in its course tone: kind, title and one line of
 * meta (lecturers · semester · place). With [onOpenDescription] the head opens
 * the description, labelled [descriptionLabel]. [roundsBottom] is false when
 * the next-session strip hangs below.
 */
@Composable
fun StudAppCourseHead(
    kind: String?,
    title: String,
    meta: String,
    tone: Color,
    roundsBottom: Boolean,
    descriptionLabel: String,
    onOpenDescription: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val lettering = studAppColors().onCourseTone(tone)
    val corner = Radius.card
    val bottom = if (roundsBottom) corner else 0.dp
    val shape = RoundedCornerShape(corner, corner, bottom, bottom)
    val open = onOpenDescription?.let {
        Modifier.clickable(onClickLabel = descriptionLabel, role = Role.Button, onClick = it)
    } ?: Modifier
    Column(
        modifier.fillMaxWidth().clip(shape).background(tone).then(open).padding(Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        kind?.let {
            Text(
                it.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = lettering,
            )
        }
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall.hyphenated(),
            fontWeight = FontWeight.Bold,
            color = lettering,
            modifier = Modifier.semantics { heading() },
        )
        if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.bodyMedium, color = lettering)
        if (onOpenDescription != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    descriptionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = lettering,
                )
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = lettering,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * The next session, attached below [StudAppCourseHead]: a short label with the
 * relative start, then date and time, then the place – as a menu for each
 * room in [places] when the site delivers them, else the free-text [place].
 */
@Composable
fun StudAppNextSessionStrip(
    label: String,
    whenText: String,
    date: String,
    place: String?,
    cancelled: Boolean = false,
    modifier: Modifier = Modifier,
    places: List<EventPlace> = emptyList(),
) {
    val colors = studAppColors()
    val shape = RoundedCornerShape(0.dp, 0.dp, Radius.card, Radius.card)
    Column(
        modifier.fillMaxWidth().clip(shape).background(colors.backgroundSecondary)
            .padding(horizontal = Spacing.l, vertical = Spacing.m)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val eyebrow = MaterialTheme.typography.labelMedium
        if (isLargeTextScale()) {
            Text(label.uppercase(), style = eyebrow, fontWeight = FontWeight.Black, color = colors.accentOnSoft)
            Text(whenText.uppercase(), style = eyebrow, fontWeight = FontWeight.Black, color = colors.accentOnSoft)
        } else {
            Row {
                Text(label.uppercase(), style = eyebrow, fontWeight = FontWeight.Black, color = colors.accentOnSoft)
                Spacer(Modifier.weight(1f))
                Text(whenText.uppercase(), style = eyebrow, fontWeight = FontWeight.Black, color = colors.accentOnSoft)
            }
        }
        Text(
            date,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.onBackground,
        )
        if (cancelled) StudAppCancelledMark()
        StudAppPlaces(
            fallback = place,
            places = places,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
    }
}
