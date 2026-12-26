// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.CourseMember
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.ui.components.WidgetCard
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * The course's participants, for its lecturers. As on iOS the page holds one
 * card that opens expanded: who takes part, a round-mail to everyone and a
 * message to each. Sharing the roster as CSV stays in the bar.
 */
@Composable
internal fun ParticipantListScreen(
    viewModel: CoursesViewModel,
    courseId: String,
    onBack: () -> Unit,
    onMessageMember: ((CourseMember) -> Unit)? = null,
    onMessageAll: (() -> Unit)? = null,
    includeEmails: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val membersState by viewModel.members.collectAsStateWithLifecycle()
    LaunchedEffect(courseId) { viewModel.loadMembers(courseId) }
    val list = (membersState as? CoursesViewModel.MembersState.Loaded)?.members

    CoursePage(
        title = stringResource(R.string.course_participants),
        onBack = onBack,
        modifier = modifier,
        actions = {
            if (!list.isNullOrEmpty()) ShareParticipantsButton(list, includeEmails)
        },
    ) {
        CourseParticipantsSection(
            state = membersState,
            actions = ParticipantsSectionActions(
                onMessageMember = onMessageMember,
                onMessageAll = onMessageAll,
                onRetry = { viewModel.loadMembers(courseId) },
            ),
            initiallyExpanded = true,
        )
    }
}

/** Shares the roster as a CSV in the app's language; says so when that fails. */
@Composable
private fun ShareParticipantsButton(members: List<CourseMember>, includeEmails: Boolean) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val header = listOf(R.string.course_participants_csv_name, R.string.course_participants_csv_role)
    IconButton(
        onClick = {
            val labels = CsvLabels(
                header = header.map(resources::getString),
                email = resources.getString(R.string.course_participants_csv_email),
                roleOf = { permission -> resources.getString(roleText(permission)) },
            )
            scope.launch {
                if (!shareParticipantsCsv(context, buildParticipantsCsv(members, includeEmails, labels))) {
                    Toast.makeText(context, R.string.course_participants_export_failed, Toast.LENGTH_LONG).show()
                }
            }
        },
    ) {
        Icon(
            Icons.Default.Share,
            contentDescription = stringResource(R.string.course_participants_export_csv),
            tint = studAppColors().onBackground,
        )
    }
}

/** What the participants card can do; a `null` hides its control. */
class ParticipantsSectionActions(
    val onMessageMember: ((CourseMember) -> Unit)? = null,
    val onMessageAll: (() -> Unit)? = null,
    val onRetry: () -> Unit = {},
)

/**
 * Collapsible participants card after the iOS `CourseParticipantsSection`:
 * header with count and the lecturer-only hint, then the roster.
 */
@Composable
fun CourseParticipantsSection(
    state: CoursesViewModel.MembersState,
    actions: ParticipantsSectionActions,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false,
) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    WidgetCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = Spacing.l, vertical = Spacing.m),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            ParticipantsHeader(state, expanded) { expanded = !expanded }
            if (expanded) {
                HorizontalDivider(color = studAppColors().separator.copy(alpha = 0.4f))
                ParticipantsBody(state, actions)
            }
        }
    }
}

@Composable
private fun ParticipantsHeader(state: CoursesViewModel.MembersState, expanded: Boolean, onToggle: () -> Unit) {
    val colors = studAppColors()
    val hint = stringResource(
        if (expanded) R.string.course_participants_collapse_hint else R.string.course_participants_expand_hint,
    )
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = hint, role = Role.Button, onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Groups, contentDescription = null, tint = colors.accent)
        Spacer(Modifier.width(Spacing.s))
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.course_participants),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onBackground,
                )
                if (state is CoursesViewModel.MembersState.Loaded) {
                    Spacer(Modifier.width(Spacing.xs))
                    Text(
                        "(${state.members.size})",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            Text(
                stringResource(R.string.course_participants_lecturer_only),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(Spacing.s))
        Icon(
            Icons.Default.ExpandMore,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(20.dp).rotate(if (expanded) 0f else -90f),
        )
    }
}

/** The opened card: loading / empty / error / roster. */
@Composable
private fun ParticipantsBody(state: CoursesViewModel.MembersState, actions: ParticipantsSectionActions) {
    when (state) {
        is CoursesViewModel.MembersState.Loading -> Column(
            Modifier.fillMaxWidth().padding(vertical = Spacing.m).semantics(mergeDescendants = true) {},
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            CircularProgressIndicator(Modifier.size(24.dp))
            SecondaryLine(stringResource(R.string.course_participants_loading))
        }
        is CoursesViewModel.MembersState.Error -> Column {
            SecondaryLine(stringResource(R.string.course_participants_error_message))
            // No pull-to-refresh on this page, so the card keeps a way to try again.
            TextButton(onClick = actions.onRetry) { Text(stringResource(R.string.courses_retry)) }
        }
        is CoursesViewModel.MembersState.Loaded -> if (state.members.isEmpty()) {
            SecondaryLine(stringResource(R.string.course_participants_empty))
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                actions.onMessageAll?.let { MessageAllButton(it) }
                state.members.forEach { ParticipantRow(it, actions.onMessageMember) }
            }
        }
    }
}

@Composable
private fun SecondaryLine(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = studAppColors().onSurfaceVariant,
        modifier = Modifier.padding(vertical = Spacing.xs),
    )
}

@Composable
private fun MessageAllButton(onClick: () -> Unit) {
    val colors = studAppColors()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = HitTarget.minimum)
            .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Campaign, contentDescription = null, tint = colors.accent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(Spacing.xs))
        Text(
            stringResource(R.string.course_participants_message_all),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = colors.accent,
        )
    }
}

@Composable
private fun ParticipantRow(
    member: CourseMember,
    onMessageMember: ((CourseMember) -> Unit)?,
) {
    val colors = studAppColors()
    Row(
        Modifier.fillMaxWidth().padding(vertical = Spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
            Text(member.name, style = MaterialTheme.typography.bodyLarge, color = colors.onBackground)
            Text(
                stringResource(roleText(member.permission)),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
        }
        if (onMessageMember != null) {
            IconButton(onClick = { onMessageMember(member) }) {
                Icon(
                    Icons.Outlined.Email,
                    contentDescription = stringResource(R.string.course_participants_message),
                    tint = colors.accent,
                )
            }
        }
    }
}

@StringRes
private fun roleText(permission: String): Int = when (permission) {
    "dozent" -> R.string.course_participants_role_dozent
    "tutor" -> R.string.course_participants_role_tutor
    "autor" -> R.string.course_participants_role_autor
    else -> R.string.course_participants_role_user
}

/** The words of the CSV in the app's language: the first two column names, the address column, the roles. */
internal class CsvLabels(val header: List<String>, val email: String, val roleOf: (String) -> String)

private val CSV_INJECTION_TRIGGERS = setOf('=', '+', '-', '@', '\t', '\r')
private val CSV_QUOTE_TRIGGERS = setOf(',', '"', '\n', '\r')

/** Encodes one RFC-4180 CSV cell with CSV-injection defense: a leading formula
 *  trigger gets a `'` neutralizer before quoting. */
private fun csvCell(v: String): String {
    val guarded = if (v.firstOrNull() in CSV_INJECTION_TRIGGERS) "'$v" else v
    return if (guarded.any { it in CSV_QUOTE_TRIGGERS }) {
        "\"" + guarded.replace("\"", "\"\"") + "\""
    } else {
        guarded
    }
}

/**
 * Serializes the roster as RFC-4180 CSV (CRLF rows, header first). It starts
 * with a byte order mark; without it spreadsheets misread the umlauts.
 *
 * Other people's e-mail addresses leave the app only for those who teach the
 * course (dozent/tutor) – they need them to organise it. Everyone else gets
 * names and roles only, no address column at all.
 */
internal fun buildParticipantsCsv(members: List<CourseMember>, includeEmails: Boolean, labels: CsvLabels): String {
    val header = if (includeEmails) labels.header + labels.email else labels.header
    val rows = members.map { member ->
        listOfNotNull(member.name, labels.roleOf(member.permission), member.email.orEmpty().takeIf { includeEmails })
    }
    return (listOf(header) + rows).joinToString("", prefix = "\uFEFF") { cells ->
        cells.joinToString(",", transform = ::csvCell) + "\r\n"
    }
}

/**
 * Writes the roster into a folder of its own and shares it (FileProvider);
 * false when that failed. The one before goes: an app that still holds its
 * address must not find another course's roster there.
 */
private suspend fun shareParticipantsCsv(context: Context, csv: String): Boolean = suspendCatching {
    val file = withContext(Dispatchers.IO) {
        val exports = File(context.cacheDir, "export/participants")
        exports.deleteRecursively()
        File(File(exports, UUID.randomUUID().toString()).apply { mkdirs() }, "participants.csv")
            .apply { writeText(csv) }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, null))
}.isSuccess
