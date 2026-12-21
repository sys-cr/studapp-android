// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import de.studapp2.open.core.domain.ExternalLinkSanitizer
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.domain.blubber.BlubberCapability
import de.studapp2.open.core.domain.courseware.CoursewareCapability
import de.studapp2.open.core.domain.courseware.CoursewareWebLink
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.jsonapi.WebLoginTicketClient
import de.studapp2.open.feature.courseware.CoursewareActions
import de.studapp2.open.feature.courseware.CoursewareCardViewModel
import de.studapp2.open.feature.courseware.CoursewareCourseCard
import de.studapp2.open.feature.courseware.CoursewareRoot
import de.studapp2.open.feature.courseware.CoursewareViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf

/** The signed-in site, or null while it loads (and when it is gone). */
@Composable
internal fun rememberOrganization(session: SessionState): Organization? {
    val organizations: OrganizationRepository = koinInject()
    val organization by produceState<Organization?>(null, session.orgId) {
        value = suspendCatching { organizations.getOrganizationById(session.orgId) }.getOrNull()
    }
    return organization
}

/**
 * The Courseware card of a course page. Without the registry feature the
 * card view model sends nothing; with it, one request decides the card.
 */
@Composable
internal fun CoursewareCourseCardHost(
    session: SessionState,
    organization: Organization?,
    courseId: String,
    onOpen: (singleUnitId: String?) -> Unit,
) {
    // The site is read from the local snapshot first; until then there is no card.
    organization ?: return
    val enabled = CoursewareCapability.isEnabled(organization)
    val viewModel: CoursewareCardViewModel = koinViewModel(key = "courseware-card-$courseId-$enabled") {
        parametersOf(session.orgId, session.jsonApiBaseUrl, courseId, enabled)
    }
    CoursewareCourseCard(viewModel, onOpen)
}

/** Courseware of [courseId], opened from its card. */
@Composable
internal fun CoursewareRoute(
    session: SessionState,
    organization: Organization?,
    courseId: String,
    startUnitId: String?,
    onClose: () -> Unit,
    onOpenChatChannel: (threadId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tickets: WebLoginTicketClient = koinInject { parametersOf(session.jsonApiBaseUrl, session.orgId) }
    val viewModel: CoursewareViewModel = koinViewModel(key = "courseware-$courseId-$startUnitId") {
        parametersOf(session.orgId, session.jsonApiBaseUrl, courseId, startUnitId)
    }
    CoursewareRoot(
        viewModel = viewModel,
        actions = CoursewareActions(
            openWeb = { path -> openCoursewareInWeb(context, scope, tickets, organization, path) },
            openExternal = { url -> if (ExternalLinkSanitizer.isSafe(url)) context.openInDefaultBrowser(url) },
            openBlubber = onOpenChatChannel.takeIf { BlubberCapability.isEnabled(organization ?: return@takeIf false) },
            instanceHosts = instanceHosts(organization, session),
        ),
        onClose = onClose,
        modifier = modifier,
    )
}

/**
 * Opens [path] below the site's own web address – never an address from a
 * payload. A one-time web-login ticket signs the browser in where the
 * instance offers one; otherwise the plain link opens.
 */
private fun openCoursewareInWeb(
    context: Context,
    scope: CoroutineScope,
    tickets: WebLoginTicketClient,
    organization: Organization?,
    path: String,
) {
    val webBase = organization?.webHomeUrl
    val webLoginRoute = organization?.webLoginRoute
    val plain = CoursewareWebLink.pageUrl(webBase, path) ?: return
    val returnTo = CoursewareWebLink.returnTo(webBase, path)
    scope.launch {
        val url = if (webLoginRoute != null && returnTo != null) {
            tickets.ticketUrl(webLoginRoute, returnTo) ?: plain
        } else {
            plain
        }
        context.openInDefaultBrowser(url)
    }
}

/** The host names under which the instance serves its own files. */
private fun instanceHosts(organization: Organization?, session: SessionState): Set<String> = listOfNotNull(
    organization?.host,
    ExternalLinkSanitizer.hostOf(organization?.webHomeUrl),
    ExternalLinkSanitizer.hostOf(session.jsonApiBaseUrl),
).map { it.lowercase() }.toSet()
