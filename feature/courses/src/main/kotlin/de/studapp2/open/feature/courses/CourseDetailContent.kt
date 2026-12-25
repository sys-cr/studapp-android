// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.CourseCardSetting
import de.studapp2.open.core.domain.CourseCards
import de.studapp2.open.core.domain.Event
import de.studapp2.open.core.domain.EventPlace
import de.studapp2.open.core.domain.courseCardCatalog
import de.studapp2.open.core.domain.splitNextSession
import de.studapp2.open.ui.components.LocalNowMillis
import de.studapp2.open.ui.components.StudAppBlock
import de.studapp2.open.ui.components.StudAppCourseHead
import de.studapp2.open.ui.components.StudAppNextSessionStrip
import de.studapp2.open.ui.components.StudAppRimSurface
import de.studapp2.open.ui.components.StudAppSectionHeading
import de.studapp2.open.ui.components.StudAppSessionRow
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.components.rememberSessionLeadingWidth
import de.studapp2.open.ui.format.LocalizedDateFormat
import de.studapp2.open.ui.format.isSameDay
import de.studapp2.open.ui.format.rememberDateFormat
import de.studapp2.open.ui.format.sessionWhenText
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

/** What the course page shows besides the course itself. */
data class CourseDetailData(
    val course: Course,
    /** Upcoming sessions, earliest first (at most three). */
    val upcoming: List<Event>,
    val semesterLabel: String?,
    val lecturerNames: List<String>,
    val lecturerCount: Int,
    val announcementCount: Int,
    /** Topics of the newest announcements, newest first; the card shows three. */
    val announcementTopics: List<String> = emptyList(),
    /** Tutors, listed on the lecturers card after the lecturers. */
    val tutorNames: List<String> = emptyList(),
    /** Shown only to lecturers; `null` hides the tile. */
    val participantCount: Int?,
    val isLecturer: Boolean,
    /** Rooms of the next session from the site's places route; empty keeps the free-text room. */
    val nextSessionPlaces: List<EventPlace> = emptyList(),
    /**
     * Whether the site announced announcements and files. A card for
     * something the site does not offer is not part of the arrangement, so it
     * appears neither on the page nor in the sheet. Both default to `true`,
     * which is what the page did before it asked.
     */
    val hasAnnouncements: Boolean = true,
    val hasFiles: Boolean = true,
    /** Whether this course has a chat card to show. */
    val hasBlubber: Boolean = false,
)

/** Where the course page leads. */
data class CourseDetailNavigation(
    val onOpenDescription: () -> Unit = {},
    val onOpenSchedulePlan: () -> Unit = {},
    val onOpenLecturers: () -> Unit = {},
    val onOpenParticipants: () -> Unit = {},
    val onOpenFiles: () -> Unit = {},
    val onOpenAnnouncements: () -> Unit = {},
    val onOpenInStudIp: () -> Unit = {},
)

/**
 * The course page: head in the course tone (tap → description) with the next
 * session attached, the schedule plan from the session after it, destination
 * tiles for lecturers, participants (lecturers only), files and announcements,
 * the course chat, forum, Courseware, and the pointer to the tools on the Stud.IP website.
 */
@Composable
fun CourseDetailContent(
    data: CourseDetailData,
    navigation: CourseDetailNavigation,
    modifier: Modifier = Modifier,
    /** The arrangement this course follows; the app reads it per course. */
    cards: List<CourseCardSetting> = CourseCards.DEFAULT,
    // Filled by the app where the chat's dependencies live; empty when the
    // institution has no chat or this course has no channel.
    blubberCard: @Composable () -> Unit = {},
    // Forum tile among the tools, filled by the app; empty where the site
    // has not switched the forum on.
    forumCard: @Composable () -> Unit = {},
    // Courseware card (id "courseware"), filled by the app; empty unless the
    // site reports Courseware and the course has a unit that may be opened.
    coursewareCard: @Composable () -> Unit = {},
) {
    val (next, later) = data.upcoming.splitNextSession()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = bottomBarInset())
            .padding(horizontal = Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        Column {
            CourseHead(data, roundsBottom = next == null)
            next?.let { NextSession(it, data.nextSessionPlaces) }
        }
        cards.courseCardCatalog(data.cardCatalog()).forEach { card ->
            if (card.visible) {
                CourseCard(card.key, data, later, navigation, blubberCard) {
                    forumCard()
                    coursewareCard()
                }
            }
        }
        Spacer(Modifier.height(Spacing.xl))
    }
}

/**
 * The cards a course can fill, for the sheet, which knows the course before
 * the page has assembled its data.
 */
internal fun cardCatalogOf(
    course: Course?,
    announcementCount: Int,
    isLecturer: Boolean,
    hasBlubber: Boolean,
): Set<String> = buildSet {
    if (course?.description?.isNotBlank() == true) add(CourseCards.DESCRIPTION)
    add(CourseCards.SCHEDULE_PLAN)
    if (announcementCount >= 0) add(CourseCards.ANNOUNCEMENTS)
    add(CourseCards.LECTURERS)
    if (isLecturer) add(CourseCards.PARTICIPANTS)
    add(CourseCards.FILES)
    if (hasBlubber) add(CourseCards.BLUBBER)
    add(CourseCards.TOOLS)
}

/** The cards this course can fill. */
internal fun CourseDetailData.cardCatalog(): Set<String> = buildSet {
    if (course.description?.isNotBlank() == true) add(CourseCards.DESCRIPTION)
    add(CourseCards.SCHEDULE_PLAN)
    if (hasAnnouncements) add(CourseCards.ANNOUNCEMENTS)
    add(CourseCards.LECTURERS)
    if (isLecturer) add(CourseCards.PARTICIPANTS)
    if (hasFiles) add(CourseCards.FILES)
    if (hasBlubber) add(CourseCards.BLUBBER)
    add(CourseCards.TOOLS)
}

@Composable
private fun CourseCard(
    key: String,
    data: CourseDetailData,
    later: List<Event>,
    navigation: CourseDetailNavigation,
    blubberCard: @Composable () -> Unit,
    toolCards: @Composable () -> Unit,
) {
    when (key) {
        CourseCards.DESCRIPTION -> DescriptionBlock(data.course, navigation.onOpenDescription)
        CourseCards.SCHEDULE_PLAN -> SchedulePlanBlock(
            later,
            hasAny = data.upcoming.isNotEmpty(),
            data.course,
            navigation.onOpenSchedulePlan,
        )
        CourseCards.ANNOUNCEMENTS -> AnnouncementsBlock(data, navigation.onOpenAnnouncements)
        CourseCards.LECTURERS -> LecturersBlock(data, navigation.onOpenLecturers)
        CourseCards.PARTICIPANTS -> CountBlock(
            title = stringResource(R.string.course_participants),
            body = stringResource(R.string.course_participants_body),
            count = data.participantCount,
            tag = "participants",
            onClick = navigation.onOpenParticipants,
        )
        CourseCards.FILES -> CountBlock(
            title = stringResource(R.string.course_files),
            body = stringResource(R.string.course_files_body),
            count = null,
            tag = "files",
            onClick = navigation.onOpenFiles,
        )
        CourseCards.BLUBBER -> blubberCard()
        CourseCards.TOOLS -> Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            StudAppSectionHeading(stringResource(R.string.course_tools))
            toolCards()
            ToolsBlock(navigation.onOpenInStudIp)
        }
    }
}

/** The course's description, as far as it fits; the card opens the whole text. */
@Composable
private fun DescriptionBlock(course: Course, onOpen: () -> Unit) {
    val colors = studAppColors()
    StudAppBlock(title = stringResource(R.string.course_description), onClick = onOpen) {
        Text(
            text = course.description.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("course.detail.card.description"),
        )
    }
}

/** The newest announcements by topic, as on iOS; the card opens all of them. */
@Composable
private fun AnnouncementsBlock(data: CourseDetailData, onOpen: () -> Unit) {
    val colors = studAppColors()
    StudAppBlock(
        title = stringResource(R.string.course_announcements),
        badge = data.announcementCount.takeIf { it > 0 }?.toString(),
        onClick = onOpen,
    ) {
        Column(
            Modifier.testTag("course.detail.card.announcements"),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            if (data.announcementTopics.isEmpty()) {
                Text(
                    text = stringResource(R.string.course_announcements_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            data.announcementTopics.take(ANNOUNCEMENT_PREVIEWS).forEachIndexed { index, topic ->
                if (index > 0) HorizontalDivider()
                Text(
                    text = topic,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Who teaches the course: lecturers, then tutors. */
@Composable
private fun LecturersBlock(data: CourseDetailData, onOpen: () -> Unit) {
    val colors = studAppColors()
    val people = data.lecturerNames + data.tutorNames
    StudAppBlock(
        title = stringResource(R.string.course_lecturers),
        badge = data.lecturerCount.takeIf { it > 0 }?.toString(),
        onClick = onOpen,
    ) {
        Text(
            text = people.take(4).joinToString(", ")
                .ifBlank { stringResource(R.string.course_lecturers_empty) },
            style = MaterialTheme.typography.bodySmall,
            color = if (people.isEmpty()) colors.onSurfaceVariant else colors.onBackground,
            modifier = Modifier.testTag("course.detail.card.lecturers"),
        )
    }
}

/** A card that names where it leads and how much is there. */
@Composable
private fun CountBlock(title: String, body: String, count: Int?, tag: String, onClick: () -> Unit) {
    val colors = studAppColors()
    StudAppBlock(title = title, badge = count?.takeIf { it > 0 }?.toString(), onClick = onClick) {
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier.testTag("course.detail.card.$tag"),
        )
    }
}

@Composable
private fun CourseHead(data: CourseDetailData, roundsBottom: Boolean) {
    val course = data.course
    val meta = listOfNotNull(
        data.lecturerNames.joinToString(", ").takeIf { it.isNotBlank() },
        data.semesterLabel?.takeIf { it.isNotBlank() },
        course.location?.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    StudAppCourseHead(
        kind = courseTypeLabel(course.courseType),
        title = course.displayTitle,
        meta = meta,
        tone = studAppColors().colorForCourse(course.colorGroup, course.id),
        roundsBottom = roundsBottom,
        descriptionLabel = stringResource(R.string.course_description),
        // The description has a card of its own, which can be moved or
        // switched off; a second way in from the head would quietly survive
        // switching that card off.
        onOpenDescription = null,
        modifier = Modifier.testTag("course.detail.head"),
    )
}

@Composable
private fun NextSession(event: Event, places: List<EventPlace>) {
    StudAppNextSessionStrip(
        label = stringResource(R.string.course_next_session),
        whenText = sessionWhenText(event.start, event.end),
        date = sessionDateLine(event),
        place = event.location?.takeIf { it.isNotBlank() },
        places = places,
    )
}

/** Time range, with the day in front unless the session is today. */
@Composable
private fun sessionDateLine(event: Event): String {
    val timeFmt = rememberDateFormat(LocalizedDateFormat.Style.TIME)
    val dayFmt = rememberDateFormat(LocalizedDateFormat.Style.SHORT_WEEKDAY_DAY_MONTH)
    val range = timeFmt.formatEpochSeconds(event.start) + "–" + timeFmt.formatEpochSeconds(event.end)
    val today = isSameDay(event.start * MILLIS, LocalNowMillis.current())
    return if (today) range else dayFmt.formatEpochSeconds(event.start) + " · " + range
}

/** The sessions after the next one; the whole block opens the plan. */
@Composable
private fun SchedulePlanBlock(later: List<Event>, hasAny: Boolean, course: Course, onOpen: () -> Unit) {
    val colors = studAppColors()
    val tone = colors.colorForCourse(course.colorGroup, course.id)
    val timeFmt = rememberDateFormat(LocalizedDateFormat.Style.TIME)
    val dayFmt = rememberDateFormat(LocalizedDateFormat.Style.SHORT_WEEKDAY_DAY_MONTH)
    StudAppBlock(title = stringResource(R.string.course_schedule_plan), onClick = onOpen) {
        if (later.isEmpty()) {
            Text(
                stringResource(if (hasAny) R.string.course_schedule_no_more else R.string.course_schedule_empty),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        } else {
            val labels = remember(later, timeFmt, dayFmt) {
                later.map { dayFmt.formatEpochSeconds(it.start) to timeFmt.formatEpochSeconds(it.start) }
            }
            val leadingWidth = rememberSessionLeadingWidth(labels)
            Column {
                later.forEachIndexed { index, event ->
                    if (index > 0) HorizontalDivider(Modifier.padding(vertical = Spacing.m))
                    StudAppSessionRow(
                        day = labels[index].first,
                        time = labels[index].second,
                        title = event.displayTitle ?: course.displayTitle,
                        place = event.location?.takeIf { it.isNotBlank() },
                        tone = tone,
                        cancelled = event.isCancelled,
                        leadingWidth = leadingWidth,
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolsBlock(onOpenInStudIp: () -> Unit) {
    val colors = studAppColors()
    // No heading of its own: it closes the tools section, which has one.
    StudAppRimSurface(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(horizontal = Spacing.l, vertical = Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            Text(
                text = stringResource(R.string.course_tools_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = HitTarget.minimum)
                    .clickable(
                        onClickLabel = stringResource(UiR.string.ui_a11y_open),
                        role = Role.Button,
                        onClick = onOpenInStudIp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    tint = colors.accentOnSoft,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(Spacing.s))
                Text(
                    text = stringResource(R.string.course_open_in_studip),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentOnSoft,
                )
            }
        }
    }
}

private const val MILLIS = 1000L

/** Announcements the card lists before it leads to all of them. */
private const val ANNOUNCEMENT_PREVIEWS = 3
