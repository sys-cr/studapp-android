// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.CourseMember
import de.studapp2.open.ui.components.LoadingView
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppErrorState
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.bottomBarPadding
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import java.io.File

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
    val colors = studAppColors()
    val context = LocalContext.current
    val membersState by viewModel.members.collectAsStateWithLifecycle()
    LaunchedEffect(courseId) { viewModel.loadMembers(courseId) }
    val loaded = membersState as? CoursesViewModel.MembersState.Loaded

    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Spacing.s, vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StudAppBackButton(
                    title = stringResource(R.string.course_participants),
                    contentDescription = stringResource(R.string.course_back),
                    onClick = onBack,
                )
                Spacer(Modifier.weight(1f))
                val list = loaded?.members
                if (!list.isNullOrEmpty()) {
                    if (onMessageAll != null) {
                        IconButton(onClick = onMessageAll) {
                            Icon(
                                Icons.Default.Campaign,
                                contentDescription = stringResource(R.string.course_participants_message_all),
                                tint = colors.onBackground,
                            )
                        }
                    }
                    IconButton(onClick = { shareParticipantsCsv(context, list, includeEmails) }) {
                        Icon(
                            Icons.Default.Share,
                            contentDescription = stringResource(R.string.course_participants_export_csv),
                            tint = colors.onBackground,
                        )
                    }
                }
            }
            ParticipantListBody(
                state = membersState,
                onMessageMember = onMessageMember,
                onRetry = { viewModel.loadMembers(courseId) },
            )
        }
    }
}

/** Renders the roster body: loading / error+retry / empty / list. */
@Composable
private fun ParticipantListBody(
    state: CoursesViewModel.MembersState,
    onMessageMember: ((CourseMember) -> Unit)?,
    onRetry: () -> Unit,
) {
    val colors = studAppColors()
    when (state) {
        is CoursesViewModel.MembersState.Loading -> LoadingView()
        is CoursesViewModel.MembersState.Error -> StudAppErrorState(
            title = stringResource(R.string.course_participants_error_title),
            message = stringResource(R.string.course_participants_error_message),
            retryLabel = stringResource(R.string.courses_retry),
            onRetry = onRetry,
        )
        is CoursesViewModel.MembersState.Loaded -> {
            if (state.members.isEmpty()) {
                Text(
                    stringResource(R.string.course_participants_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(Spacing.l),
                )
            } else {
                LazyColumn(
                    Modifier.fillMaxSize().padding(horizontal = Spacing.l),
                    contentPadding = bottomBarPadding(),
                ) {
                    items(state.members, key = { it.id }) { m ->
                        ParticipantRow(member = m, onMessageMember = onMessageMember)
                    }
                }
            }
        }
    }
}

@Composable
private fun ParticipantRow(
    member: CourseMember,
    onMessageMember: ((CourseMember) -> Unit)?,
) {
    val colors = studAppColors()
    Row(
        Modifier.fillMaxWidth().padding(vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            member.name,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onBackground,
            modifier = Modifier.weight(1f),
        )
        Text(roleLabel(member.permission), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        if (onMessageMember != null) {
            IconButton(onClick = { onMessageMember(member) }) {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(R.string.course_participants_message),
                    tint = colors.accent,
                )
            }
        }
    }
}

@Composable
private fun roleLabel(permission: String): String = stringResource(
    when (permission) {
        "dozent" -> R.string.course_participants_role_dozent
        "tutor" -> R.string.course_participants_role_tutor
        "autor" -> R.string.course_participants_role_autor
        else -> R.string.course_participants_role_user
    },
)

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
 * Serializes the roster as RFC-4180 CSV (CRLF rows, header first).
 *
 * Other people's e-mail addresses leave the app only for those who teach the
 * course (dozent/tutor) – they need them to organise it. Everyone else gets
 * names and roles only, no address column at all.
 */
internal fun buildParticipantsCsv(members: List<CourseMember>, includeEmails: Boolean): String = buildString {
    append(if (includeEmails) "Name,Role,Email\r\n" else "Name,Role\r\n")
    members.forEach {
        append(csvCell(it.name)).append(',').append(csvCell(it.permission))
        if (includeEmails) append(',').append(csvCell(it.email ?: ""))
        append("\r\n")
    }
}

/** Writes the roster to a CSV in cacheDir/export and shares it (FileProvider). */
private fun shareParticipantsCsv(
    context: Context,
    members: List<CourseMember>,
    includeEmails: Boolean,
) {
    runCatching {
        val dir = File(context.cacheDir, "export").apply { mkdirs() }
        val file = File(dir, "participants.csv")
        file.writeText(buildParticipantsCsv(members, includeEmails))
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, null))
    }
}
