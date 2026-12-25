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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.feature.forum.ForumOverviewContent
import de.studapp2.open.feature.forum.ForumOverviewViewModel
import de.studapp2.open.feature.forum.ForumThreadItem
import de.studapp2.open.feature.forum.ForumThreadRef
import de.studapp2.open.ui.components.StudAppBlock
import de.studapp2.open.ui.components.StudAppRelativeTimestamp
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.isLargeTextScale
import de.studapp2.open.ui.theme.studAppColors
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf
import de.studapp2.open.feature.forum.R as ForumR
import de.studapp2.open.ui.R as UiR

/** How many threads the widget shows. */
private const val THREADS = 3

private val TIME_SIZE = 12.sp

/**
 * The threads of all current courses that were posted in last, unread ones
 * marked. A row opens its thread, everything else the forums of all courses.
 *
 * @param onOpen Opens the forums, with the thread on top when one is named.
 */
@Composable
internal fun ForumHomeWidget(content: ForumOverviewContent, onOpen: (ForumThreadRef?) -> Unit) {
    StudAppBlock(
        title = stringResource(R.string.home_forum),
        onClick = { onOpen(null) },
        modifier = Modifier.testTag("home.widget.forum"),
    ) {
        when (content) {
            ForumOverviewContent.Loading -> EmptyLine(stringResource(R.string.home_forum_loading))
            ForumOverviewContent.WebOnly -> EmptyLine(stringResource(ForumR.string.forum_overview_web_only_title))
            ForumOverviewContent.Error -> EmptyLine(stringResource(R.string.home_forum_error))
            is ForumOverviewContent.Threads -> LatestThreads(content.threads.take(THREADS), onOpen)
        }
    }
}

@Composable
private fun LatestThreads(threads: List<ForumThreadItem>, onOpen: (ForumThreadRef?) -> Unit) {
    if (threads.isEmpty()) {
        EmptyLine(stringResource(R.string.home_forum_empty))
        return
    }
    val openLabel = stringResource(UiR.string.ui_a11y_open)
    Column {
        threads.forEachIndexed { index, item ->
            val thread = item.thread
            if (index > 0) HorizontalDivider(Modifier.padding(start = Spacing.s))
            ThreadRow(
                item = item,
                modifier = Modifier
                    .heightIn(min = HitTarget.minimum)
                    .clickable(onClickLabel = openLabel, role = Role.Button) {
                        onOpen(ForumThreadRef(thread.courseId, thread.id))
                    }
                    .padding(vertical = Spacing.xs),
            )
        }
    }
}

/**
 * A thread in two lines: the title with the unread count, below it the course
 * with the time. An unread one carries the dot and a bold title.
 */
@Composable
private fun ThreadRow(item: ForumThreadItem, modifier: Modifier = Modifier) {
    val colors = studAppColors()
    val unread = item.unreadCount > 0
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Box(
            Modifier
                .padding(top = 6.dp)
                .size(8.dp)
                .background(if (unread) colors.accent else Color.Transparent, CircleShape),
        )
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Row(Modifier.fillMaxWidth()) {
                Text(
                    text = item.thread.title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                    color = colors.onBackground,
                    maxLines = if (isLargeTextScale()) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).alignByBaseline(),
                )
                if (unread) UnreadCount(item.unreadCount, Modifier.alignByBaseline())
            }
            // The style carries the line height, so both texts are equally tall.
            ProvideTextStyle(MaterialTheme.typography.labelMedium) {
                CourseAndTime(item.courseTitle.orEmpty(), item.thread.activityAt)
            }
        }
    }
}

/**
 * The course gives way to the time, which is never cut or wrapped. With large
 * text the time takes a line of its own.
 */
@Composable
private fun CourseAndTime(courseTitle: String, epochSeconds: Long) {
    val course: @Composable (Modifier) -> Unit = { modifier ->
        Text(
            text = courseTitle,
            color = studAppColors().onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
    }
    if (isLargeTextScale()) {
        course(Modifier)
        StudAppRelativeTimestamp(epochSeconds = epochSeconds, fontSize = TIME_SIZE)
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            course(Modifier.weight(1f).alignByBaseline())
            StudAppRelativeTimestamp(epochSeconds, Modifier.alignByBaseline(), fontSize = TIME_SIZE)
        }
    }
}

@Composable
private fun UnreadCount(count: Int, modifier: Modifier = Modifier) {
    val spoken = pluralStringResource(ForumR.plurals.forum_unread_a11y, count, count)
    Text(
        text = count.toString(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = studAppColors().accent,
        modifier = modifier.padding(start = Spacing.s).semantics { contentDescription = spoken },
    )
}

/**
 * The forum widget with a screen model of its own, so that search and filters
 * of the overview do not reach it.
 *
 * @param refreshing Whether the home screen is being pulled to refresh.
 */
@Composable
internal fun ForumHomeSlot(session: SessionState, refreshing: Boolean, onOpen: (ForumThreadRef?) -> Unit) {
    val viewModel: ForumOverviewViewModel = koinViewModel(key = "forum-home-${session.orgId}") {
        parametersOf(session.orgId, session.jsonApiBaseUrl)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.appearAsWidget()
        onPauseOrDispose { }
    }
    LaunchedEffect(refreshing) { if (refreshing) viewModel.load() }
    ForumHomeWidget(content = state.content) { thread ->
        thread?.let { viewModel.willOpen(it.courseId) }
        onOpen(thread)
    }
}
