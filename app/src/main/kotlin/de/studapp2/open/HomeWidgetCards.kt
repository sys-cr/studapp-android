// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.text.HtmlCompat
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.Event
import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.Message
import de.studapp2.open.core.domain.StudIpBody
import de.studapp2.open.core.domain.splitNextSession
import de.studapp2.open.ui.components.LocalNowMillis
import de.studapp2.open.ui.components.StudAppBlock
import de.studapp2.open.ui.components.StudAppCourseAvatar
import de.studapp2.open.ui.components.StudAppCourseAvatarSize
import de.studapp2.open.ui.components.StudAppNextUpEntry
import de.studapp2.open.ui.components.StudAppRelativeTimestamp
import de.studapp2.open.ui.components.StudAppSessionRow
import de.studapp2.open.ui.components.rememberSessionLeadingWidth
import de.studapp2.open.ui.format.LocalizedDateFormat
import de.studapp2.open.ui.format.isSameDay
import de.studapp2.open.ui.format.rememberDateFormat
import de.studapp2.open.ui.format.sessionWhenText
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.StudAppColors
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

/** Announcements: the newest unread ones, each with the brand dot and when it came. */
@Composable
internal fun AnnouncementsHomeWidget(
    items: List<Announcement>,
    totalUnread: Int,
    onClick: () -> Unit,
) {
    StudAppBlock(
        title = stringResource(R.string.home_announcements),
        badge = totalUnread.takeIf { it > items.size }?.toString(),
        onClick = onClick,
    ) {
        if (items.isEmpty()) {
            EmptyLine(stringResource(R.string.home_announcements_empty))
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                items.forEach { DotRow(title = it.title, titleLines = 2, epochSeconds = it.mkdate) }
            }
        }
    }
}

/** Unread messages received, newest first; each row opens its message. */
@Composable
internal fun MessagesHomeWidget(
    messages: List<Message>,
    totalUnread: Int,
    onClick: () -> Unit,
    onOpenMessage: (String) -> Unit,
) {
    StudAppBlock(
        title = stringResource(R.string.home_messages),
        badge = totalUnread.takeIf { it > messages.size }?.toString(),
        onClick = onClick,
    ) {
        if (messages.isEmpty()) {
            EmptyLine(stringResource(R.string.home_messages_empty))
            return@StudAppBlock
        }
        val openLabel = stringResource(UiR.string.ui_a11y_open)
        Column {
            messages.forEachIndexed { index, message ->
                val preview = remember(message.body) { message.body.plainPreview() }
                DotRow(
                    title = message.subject,
                    titleLines = 1,
                    epochSeconds = message.mkdate,
                    detail = preview.takeIf { it.isNotEmpty() },
                    modifier = Modifier
                        .heightIn(min = HitTarget.minimum)
                        .clickable(onClickLabel = openLabel, role = Role.Button) { onOpenMessage(message.id) }
                        .padding(vertical = Spacing.xxs),
                )
                if (index < messages.lastIndex) HorizontalDivider(Modifier.padding(start = Spacing.s))
            }
        }
    }
}

/** Files newly provided in the courses, with their type tile and when they came. */
@Composable
internal fun RecentFilesHomeWidget(
    files: List<FileRef>,
    loading: Boolean,
    onClick: () -> Unit,
) {
    val colors = studAppColors()
    StudAppBlock(title = stringResource(R.string.home_files), onClick = onClick) {
        if (files.isEmpty()) {
            EmptyLine(stringResource(if (loading) R.string.home_files_loading else R.string.home_files_empty))
            return@StudAppBlock
        }
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            files.forEach { file ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HomeFileTile(file.mimeType.orEmpty())
                    Column(
                        Modifier.weight(1f).padding(start = Spacing.m),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = file.name,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        StudAppRelativeTimestamp(epochSeconds = file.mkdate, fontSize = CAPTION)
                    }
                }
            }
        }
    }
}

/** "Current course": the course of the next session, else the first enrolled one. */
@Composable
internal fun CurrentCourseHomeWidget(
    course: Course,
    onClick: () -> Unit,
) {
    val colors = studAppColors()
    StudAppBlock(title = stringResource(R.string.home_courses), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StudAppCourseAvatar(
                backgroundColor = colors.colorForCourse(course.colorGroup, course.id),
                monogram = course.displayTitle.take(2),
                size = StudAppCourseAvatarSize.Medium,
                // The course's own picture where it set one; the monogram otherwise.
                imageUrl = course.avatarUrl,
            )
            Column(Modifier.weight(1f).padding(start = Spacing.m), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = course.displayTitle,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                course.subtitle?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Upcoming sessions in one block. The next session that takes place leads as
 * "next up" – when it starts, where it is – and the rest follow below a divider
 * with the course tone beside each title. Cancelled sessions carry their mark
 * and never lead.
 */
@Composable
internal fun TodayHomeWidget(
    events: List<Event>,
    courseColorGroups: Map<String, Int?>,
    onClick: () -> Unit,
    onOpenEvent: (Event) -> Unit = {},
) {
    val colors = studAppColors()
    val (next, others) = remember(events) { events.splitNextSession() }
    val toneOf: (Event) -> Color = { event -> colors.toneFor(event, courseColorGroups) }
    StudAppBlock(
        title = stringResource(R.string.home_today),
        emphasized = events.isNotEmpty(),
        onHeaderClick = onClick,
    ) {
        if (events.isEmpty()) {
            EmptyLine(stringResource(R.string.home_today_empty))
            return@StudAppBlock
        }
        val timeFmt = rememberDateFormat(LocalizedDateFormat.Style.TIME)
        val dayFmt = rememberDateFormat(LocalizedDateFormat.Style.SHORT_WEEKDAY_DAY_MONTH)
        val nowMs = LocalNowMillis.current()
        val labels = remember(others, timeFmt, dayFmt, nowMs) {
            others.map { event ->
                val startMs = event.start * MILLIS
                dayFmt.formatEpochMillis(startMs).takeUnless { isSameDay(startMs, nowMs) } to
                    timeFmt.formatEpochMillis(startMs)
            }
        }
        val leadingWidth = rememberSessionLeadingWidth(labels)
        val openLabel = stringResource(UiR.string.ui_a11y_open)
        val opening: (Event) -> Modifier = { event ->
            Modifier.clickable(onClickLabel = openLabel, role = Role.Button) { onOpenEvent(event) }
        }
        Column {
            if (next != null) {
                StudAppNextUpEntry(
                    heading = stringResource(R.string.home_next_up),
                    whenText = sessionWhenText(next.start, next.end),
                    title = next.displayTitle.orEmpty(),
                    time = timeFmt.formatEpochMillis(next.start * MILLIS) + "–" +
                        timeFmt.formatEpochMillis(next.end * MILLIS),
                    place = next.location?.takeIf { it.isNotBlank() },
                    tone = toneOf(next),
                    modifier = opening(next),
                )
                // Next up and the rows below sit apart by spacing alone, as on iOS.
                if (others.isNotEmpty()) Spacer(Modifier.height(Spacing.m))
            }
            others.forEachIndexed { index, event ->
                if (index > 0) HorizontalDivider(Modifier.padding(vertical = Spacing.m))
                val (day, time) = labels[index]
                StudAppSessionRow(
                    day = day,
                    time = time,
                    title = event.displayTitle.orEmpty(),
                    place = event.location?.takeIf { it.isNotBlank() },
                    tone = toneOf(event),
                    cancelled = event.isCancelled,
                    leadingWidth = leadingWidth,
                    modifier = opening(event),
                )
            }
        }
    }
}

private fun StudAppColors.toneFor(event: Event, groups: Map<String, Int?>): Color {
    val course = event.courseId ?: return accent
    return colorForCourse(groups[course], course)
}

@Composable
internal fun EmptyLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = studAppColors().onSurfaceVariant,
        modifier = Modifier.padding(vertical = Spacing.xxs),
    )
}

/** A row led by the brand dot: title, an optional line of detail and when it came. */
@Composable
private fun DotRow(
    title: String,
    titleLines: Int,
    epochSeconds: Long,
    modifier: Modifier = Modifier,
    detail: String? = null,
) {
    val colors = studAppColors()
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .padding(top = 6.dp)
                .size(8.dp)
                .clip(CircleShape)
                .background(colors.accent),
        )
        Column(Modifier.weight(1f).padding(start = Spacing.s), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.onBackground,
                maxLines = titleLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StudAppRelativeTimestamp(epochSeconds = epochSeconds, fontSize = CAPTION)
        }
    }
}

/**
 * The small file tile of the widget, coloured as on iOS: images in the first
 * course tone, PDFs in the danger red, everything else in the seventh tone.
 */
@Composable
private fun HomeFileTile(mimeType: String) {
    val colors = studAppColors()
    val (fill, glyph) = when {
        mimeType.startsWith("image/") -> colors.coursePalette.getOrElse(0) { colors.accent } to Icons.Filled.Image
        mimeType == "application/pdf" -> colors.danger to Icons.AutoMirrored.Filled.Article
        else -> colors.coursePalette.getOrElse(SEVENTH_TONE) { colors.accent } to Icons.Filled.Description
    }
    Box(
        Modifier
            .size(28.dp)
            .background(fill, RoundedCornerShape(6.dp))
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Icon(glyph, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
    }
}

/** The message body as one line of plain text for the preview. */
private fun String.plainPreview(): String {
    val text = if (StudIpBody.isHtml(this)) {
        HtmlCompat.fromHtml(this, HtmlCompat.FROM_HTML_MODE_COMPACT).toString()
    } else {
        this
    }
    return text.replace(WHITESPACE, " ").trim()
}

private val WHITESPACE = Regex("\\s+")

/** iOS caption size. */
private val CAPTION = 12.sp

/** Index of the course tone for files that are neither images nor PDFs. */
private const val SEVENTH_TONE = 6

private const val MILLIS = 1000L
