// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.domain.forum.ForumWebLink
import de.studapp2.open.core.domain.supportsFeature
import de.studapp2.open.feature.forum.ForumCourseCard
import de.studapp2.open.feature.forum.ForumListViewModel
import de.studapp2.open.feature.forum.ForumOverviewCard
import de.studapp2.open.feature.forum.ForumOverviewRoot
import de.studapp2.open.feature.forum.ForumRoot
import de.studapp2.open.feature.forum.ForumThreadRef
import de.studapp2.open.feature.forum.ForumThreadViewModel
import de.studapp2.open.feature.forum.ForumViewModels
import de.studapp2.open.ui.theme.Spacing
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

/** Feature id a site announces once it has switched the forum on for the app. */
private const val FORUM_FEATURE = "forum"

/**
 * Whether the app shows anything of the forum: only where the site announces
 * it. A site that does not name it, such as one with an older plugin, has not
 * switched it on.
 */
internal fun isForumAvailable(organization: Organization?): Boolean =
    organization?.supportsFeature(FORUM_FEATURE) == true

/** Whether the site is known and has no forum for the app; false while it is still being read. */
internal fun isForumSwitchedOff(organization: Organization?): Boolean =
    organization != null && !isForumAvailable(organization)

/**
 * The forum tile of a course page; nothing where the site has not switched
 * the forum on. Before Stud.IP 6.1 there is nothing for the app to read, so the tile
 * opens the forum on the website right away.
 */
@Composable
internal fun ForumCourseCardHost(
    organization: Organization?,
    courseId: String,
    openWebPath: (String) -> Unit,
    onOpen: () -> Unit,
) {
    if (!isForumAvailable(organization)) return
    ForumCourseCard { forumWebPathOf(organization, courseId)?.let(openWebPath) ?: onOpen() }
}

/**
 * Whether the course list leads to the forums of all courses: only where
 * the site switched the forum on, and not before Stud.IP 6.1, where the app cannot read any.
 */
internal fun isForumOverviewAvailable(organization: Organization?): Boolean =
    isForumAvailable(organization) && ForumWebLink.hasRedesignedForum(organization?.studipVersion)

/** The way into the overview, set like the course rows below it. */
@Composable
internal fun ForumOverviewCardHost(onOpen: () -> Unit) {
    ForumOverviewCard(onOpen, Modifier.padding(horizontal = Spacing.l, vertical = Spacing.xs))
}

/**
 * The forums of all current courses.
 *
 * @param start A thread to open on top of the list right away.
 * @param openWebPath Opens a path below the site's web root in the browser.
 */
@Composable
internal fun ForumOverviewRoute(
    session: SessionState,
    organization: Organization?,
    openWebPath: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    start: ForumThreadRef? = null,
) {
    ForumOverviewRoot(
        viewModel = koinViewModel(key = "forum-overview-${session.orgId}") {
            parametersOf(session.orgId, session.jsonApiBaseUrl)
        },
        threadModel = { courseId, discussionId -> rememberForumViewModels(session, courseId).thread(discussionId) },
        onOpenWeb = { courseId ->
            ForumWebLink.path(courseId, organization?.studipVersion)?.let { path -> { openWebPath(path) } }
        },
        onClose = onClose,
        modifier = modifier,
        start = start,
    )
}

/** Asks the courses tab to open the forums of all courses, and [thread] on top of them when one is named. */
internal data class ForumRequest(val thread: ForumThreadRef? = null)

/** The forum's web path where only the website has it; null where the app opens it itself. */
internal fun forumWebPathOf(organization: Organization?, courseId: String): String? =
    ForumWebLink.path(courseId, organization?.studipVersion)
        .takeUnless { ForumWebLink.hasRedesignedForum(organization?.studipVersion) }

/**
 * The forum of [courseId], opened from its tile.
 *
 * @param openWebPath Opens a path below the site's web root in the browser.
 */
@Composable
internal fun ForumRoute(
    session: SessionState,
    organization: Organization?,
    courseId: String,
    openWebPath: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val webPath = ForumWebLink.path(courseId, organization?.studipVersion)
    ForumRoot(
        viewModels = rememberForumViewModels(session, courseId),
        onOpenWeb = webPath?.let { path -> { openWebPath(path) } },
        onClose = onClose,
        modifier = modifier,
    )
}

/** Builds the forum's screen models from the app's own dependency graph. */
@Composable
private fun rememberForumViewModels(session: SessionState, courseId: String): ForumViewModels =
    object : ForumViewModels {
        @Composable
        override fun list(): ForumListViewModel = koinViewModel(key = "forum-$courseId") {
            parametersOf(session.orgId, session.jsonApiBaseUrl, courseId)
        }

        @Composable
        override fun thread(discussionId: String): ForumThreadViewModel = koinViewModel(
            key = "forum-thread-$discussionId",
        ) {
            parametersOf(session.orgId, session.jsonApiBaseUrl, courseId, discussionId)
        }
    }
