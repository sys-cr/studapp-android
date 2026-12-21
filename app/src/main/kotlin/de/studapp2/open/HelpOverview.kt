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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppHelpSheet
import de.studapp2.open.ui.components.StudAppIconTile
import de.studapp2.open.ui.components.StudAppIconTileSource
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppRimSurface
import de.studapp2.open.ui.components.bottomBarInset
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

/** In the order a newcomer meets the screens, as on iOS. */
private val HELP_TOPICS = listOf(
    HelpTopic("home", R.string.home_help_title, R.string.home_help_body, Icons.Default.GridView),
    HelpTopic("events", EventsR.string.events_help_title, EventsR.string.events_help_body, Icons.Default.CalendarMonth),
    HelpTopic("files", FilesR.string.files_help_title, FilesR.string.files_help_body, Icons.Default.Folder),
    HelpTopic(
        "messages",
        MessagesR.string.messages_help_title,
        MessagesR.string.messages_help_body,
        Icons.Default.Email,
    ),
    HelpTopic("courses", R.string.courses_help_title, R.string.courses_help_body, Icons.Default.School),
    HelpTopic(
        "course_detail",
        R.string.course_detail_help_title,
        R.string.course_detail_help_body,
        Icons.Default.CollectionsBookmark,
    ),
    HelpTopic(
        "announcements",
        AnnouncementsR.string.announcements_help_title,
        AnnouncementsR.string.announcements_help_body,
        Icons.Default.Campaign,
    ),
    HelpTopic("chat", BlubberR.string.blubber_help_title, BlubberR.string.blubber_help_body, Icons.Filled.Forum),
    HelpTopic("profile", R.string.profile_help_title, R.string.profile_help_body, Icons.Default.AccountCircle),
)

/** The topics as (id, title, text) in the order the overview lists them; for tests. */
internal fun helpTopicTexts(): List<Triple<String, Int, Int>> = HELP_TOPICS.map { Triple(it.id, it.title, it.body) }

/** Every in-app help topic in one list, reached from the settings' quick access. */
@Composable
internal fun HelpOverviewScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)
    val colors = studAppColors()
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    StudAppPageBackground(modifier) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottomBarInset())) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Spacing.s, vertical = Spacing.xs)) {
                StudAppBackButton(
                    title = stringResource(SettingsR.string.settings_quick_help),
                    contentDescription = stringResource(SettingsR.string.settings_back),
                    onClick = onBack,
                )
            }
            StudAppRimSurface(Modifier.padding(horizontal = Spacing.l).fillMaxWidth()) {
                Column(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.xs)) {
                    val openLabel = stringResource(UiR.string.ui_a11y_open)
                    HELP_TOPICS.forEachIndexed { index, topic ->
                        if (index > 0) HorizontalDivider()
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable(onClickLabel = openLabel, role = Role.Button) { selected = topic.id }
                                .padding(vertical = Spacing.m)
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
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(Spacing.xl))
        }
    }
    HELP_TOPICS.firstOrNull { it.id == selected }?.let { topic ->
        StudAppHelpSheet(
            title = stringResource(topic.title),
            body = stringResource(topic.body),
            icon = topic.icon,
            onDismiss = { selected = null },
        )
    }
}
