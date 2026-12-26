// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.CourseCatalogueCapability
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.domain.blubber.BlubberCapability
import de.studapp2.open.feature.settings.SettingsNavBar
import de.studapp2.open.ui.components.StudAppHelpSheet
import de.studapp2.open.ui.components.StudAppIconTile
import de.studapp2.open.ui.components.StudAppIconTileSource
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppRimSurface
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.feature.announcements.R as AnnouncementsR
import de.studapp2.open.feature.blubber.R as BlubberR
import de.studapp2.open.feature.events.R as EventsR
import de.studapp2.open.feature.files.R as FilesR
import de.studapp2.open.feature.messages.R as MessagesR
import de.studapp2.open.feature.settings.R as SettingsR
import de.studapp2.open.ui.R as UiR

/** One in-app help topic: the same title and text its screen's help sheet shows. */
private data class HelpTopic(val id: String, val title: Int, val body: Int, val icon: ImageVector)

/**
 * In the order a newcomer meets the screens, as on iOS; only what the site
 * offers, and with the text the screen itself shows there.
 */
private fun helpTopics(organization: Organization?): List<HelpTopic> = listOfNotNull(
    HelpTopic("home", R.string.home_help_title, R.string.home_help_body, Icons.Outlined.GridView),
    HelpTopic(
        "events",
        EventsR.string.events_help_title,
        EventsR.string.events_help_body,
        Icons.Outlined.CalendarMonth,
    ),
    HelpTopic("files", FilesR.string.files_help_title, FilesR.string.files_help_body, Icons.Outlined.Folder),
    HelpTopic(
        "messages",
        MessagesR.string.messages_help_title,
        MessagesR.string.messages_help_body,
        Icons.Outlined.Email,
    ),
    HelpTopic(
        "courses",
        R.string.courses_help_title,
        coursesHelpBody(CourseCatalogueCapability.isAvailable(organization)),
        Icons.Outlined.School,
    ),
    HelpTopic(
        "course_detail",
        R.string.course_detail_help_title,
        R.string.course_detail_help_body,
        Icons.Outlined.CollectionsBookmark,
    ),
    HelpTopic(
        "announcements",
        AnnouncementsR.string.announcements_help_title,
        AnnouncementsR.string.announcements_help_body,
        Icons.Outlined.Campaign,
    ),
    HelpTopic("chat", BlubberR.string.blubber_help_title, BlubberR.string.blubber_help_body, Icons.Outlined.Forum)
        .takeIf { organization != null && BlubberCapability.isEnabled(organization) },
    HelpTopic("profile", R.string.profile_help_title, R.string.profile_help_body, Icons.Outlined.AccountCircle),
)

/** The topics as (id, title, text) in the order the overview lists them; for tests. */
internal fun helpTopicTexts(organization: Organization?): List<Triple<String, Int, Int>> =
    helpTopics(organization).map { Triple(it.id, it.title, it.body) }

/** The help of the courses tab, with or without its directory. */
internal fun coursesHelpBody(catalogueAvailable: Boolean): Int =
    if (catalogueAvailable) R.string.courses_help_body else R.string.courses_help_body_mine_only

/** Every in-app help topic in one list, reached from the settings' quick access. */
@Composable
internal fun HelpOverviewScreen(organization: Organization?, onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)
    val topics = remember(organization) { helpTopics(organization) }
    val colors = studAppColors()
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    StudAppPageBackground(modifier) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottomBarInset())) {
            SettingsNavBar(title = stringResource(SettingsR.string.settings_quick_help), onBack = onBack)
            StudAppRimSurface(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.m).fillMaxWidth()) {
                Column(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.xs)) {
                    val openLabel = stringResource(UiR.string.ui_a11y_open)
                    topics.forEachIndexed { index, topic ->
                        if (index > 0) {
                            HorizontalDivider(Modifier.padding(vertical = Spacing.xxs), 0.5.dp, colors.separator)
                        }
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable(onClickLabel = openLabel, role = Role.Button) { selected = topic.id }
                                .heightIn(min = HitTarget.minimum)
                                .padding(vertical = Spacing.xs)
                                .testTag("settings.help.${topic.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
                        ) {
                            StudAppIconTile(StudAppIconTileSource.Vector(topic.icon))
                            Text(
                                stringResource(topic.title),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.onBackground,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(Spacing.xl))
        }
    }
    topics.firstOrNull { it.id == selected }?.let { topic ->
        StudAppHelpSheet(
            title = stringResource(topic.title),
            body = stringResource(topic.body),
            icon = topic.icon,
            onDismiss = { selected = null },
        )
    }
}
