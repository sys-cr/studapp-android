// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.Lecturer
import de.studapp2.open.ui.components.StudAppIconTile
import de.studapp2.open.ui.components.StudAppIconTileSize
import de.studapp2.open.ui.components.StudAppIconTileSource
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

/** Lecturers and tutors, grouped (sub-headings only when both are present). */
@Composable
internal fun CourseLecturersList(
    lecturers: List<Lecturer>,
    onContactLecturer: ((Lecturer) -> Unit)?,
) {
    val colors = studAppColors()
    if (lecturers.isEmpty()) {
        Text(
            text = stringResource(R.string.course_lecturers_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        return
    }
    val dozenten = lecturers.filter { it.permission == "dozent" }
    val tutoren = lecturers.filter { it.permission == "tutor" }
    val showHeadings = dozenten.isNotEmpty() && tutoren.isNotEmpty()
    LecturerGroup(
        heading = if (showHeadings) stringResource(R.string.course_lecturers_dozenten) else null,
        lecturers = dozenten,
        onContactLecturer = onContactLecturer,
    )
    if (showHeadings) Spacer(Modifier.height(Spacing.m))
    LecturerGroup(
        heading = if (showHeadings) stringResource(R.string.course_lecturers_tutoren) else null,
        lecturers = tutoren,
        onContactLecturer = onContactLecturer,
    )
}

@Composable
private fun LecturerGroup(
    heading: String?,
    lecturers: List<Lecturer>,
    onContactLecturer: ((Lecturer) -> Unit)?,
) {
    if (lecturers.isEmpty()) return
    val colors = studAppColors()
    if (heading != null) {
        Text(heading, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        Spacer(Modifier.height(Spacing.xs))
    }
    val contactLabel = stringResource(UiR.string.ui_a11y_open_message)
    lecturers.forEachIndexed { index, lecturer ->
        if (index > 0) Spacer(Modifier.height(Spacing.s))
        val tappable = lecturer.userId != null && onContactLecturer != null
        val rowMod = if (tappable) {
            Modifier.fillMaxWidth().clickable(
                onClickLabel = contactLabel,
                role = Role.Button,
            ) { onContactLecturer?.invoke(lecturer) }
        } else {
            Modifier.fillMaxWidth()
        }
        Row(rowMod, verticalAlignment = Alignment.CenterVertically) {
            LecturerInitialsBubble(lecturer.name)
            Spacer(Modifier.width(Spacing.s))
            Text(
                lecturer.name,
                style = MaterialTheme.typography.bodyMedium,
                color = if (tappable) colors.accentOnSoft else colors.onBackground,
                modifier = Modifier.weight(1f),
            )
            if (tappable) {
                // Brand-tinted envelope tile (mirrors iOS) signalling the row
                // contacts the lecturer – the row's click label carries the a11y text.
                StudAppIconTile(
                    source = StudAppIconTileSource.Vector(Icons.Default.Email),
                    size = StudAppIconTileSize.Compact,
                )
            }
        }
    }
}

/** Academic-title prefixes stripped before deriving lecturer initials. */
private val ACADEMIC_TITLES = setOf("prof", "dr", "phd", "pd", "dipl", "msc", "ba", "ma")

/** Picks up to two uppercase initials, skipping academic-title tokens. */
private fun lecturerInitials(name: String): String = name.split(Regex("\\s+"))
    .map { it.trim('.') }
    .filter { it.isNotEmpty() && it.lowercase() !in ACADEMIC_TITLES }
    .take(2)
    .mapNotNull { it.firstOrNull()?.uppercaseChar() }
    .joinToString("")

/** 28dp brand-tinted initials bubble leading each lecturer row (mirrors iOS). */
@Composable
private fun LecturerInitialsBubble(name: String) {
    val colors = studAppColors()
    Box(
        Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(colors.accentSoft)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = lecturerInitials(name),
            style = MaterialTheme.typography.labelSmall,
            color = colors.accentOnSoft,
        )
    }
}
