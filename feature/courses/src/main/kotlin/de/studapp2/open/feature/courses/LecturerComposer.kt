// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.core.domain.AnnouncementEditError
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.LecturerSendError
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.format.LocalizedDateFormat
import de.studapp2.open.ui.format.rememberDateFormat
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * Mutable input the composer collects before sending. Started from [draft]
 * when an existing announcement is edited, empty otherwise.
 */
private class ComposerInput(private val draft: AnnouncementEditDraft?) {
    var title by mutableStateOf(draft?.title.orEmpty())
    var body by mutableStateOf(draft?.body.orEmpty())
    var hasExpiry by mutableStateOf(draft?.hasExpiry == true)

    // Default expiry one week out (mirrors iOS), only used in announcement mode.
    var expiresAtMillis by mutableStateOf(
        draft?.expiresAtMillis ?: (System.currentTimeMillis() + 7L * 24 * 3_600 * 1_000),
    )

    /**
     * Whether leaving would lose something: any text for a new message, any
     * difference from the stored announcement when editing.
     */
    fun hasChanges(): Boolean {
        if (draft == null) return title.isNotBlank() || body.isNotBlank()
        val expiryChanged = hasExpiry != draft.hasExpiry ||
            (hasExpiry && expiresAtMillis != draft.expiresAtMillis)
        return title != draft.title || body != draft.body || expiryChanged
    }
}

/**
 * What the composer shows about its request.
 *
 * @property isSending A request is in flight; input and leaving are blocked.
 * @property errorLabel Why the last request failed, or null.
 * @property canRetry The failure is worth an explicit "try again".
 */
private data class ComposerStatus(
    val isSending: Boolean,
    @StringRes val errorLabel: Int?,
    val canRetry: Boolean,
)

/**
 * Composer for lecturer writing: a new announcement, a Rundmail, or – with
 * [editing] set – changes to an existing announcement, saved over the old one.
 */
@Composable
internal fun LecturerComposer(
    viewModel: CoursesViewModel,
    courseId: String,
    mode: CoursesViewModel.ComposerMode,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    editing: Announcement? = null,
) {
    val isMassMail = mode == CoursesViewModel.ComposerMode.MassMail
    val draft = remember(editing?.id) { editing?.let(::announcementEditDraft) }
    val input = remember(editing?.id) { ComposerInput(draft) }
    val course = resolveCourse(viewModel, courseId)
    val status = composerStatus(viewModel, editing?.id)

    LaunchedEffect(Unit) {
        viewModel.resetAnnounce()
        viewModel.resetAnnouncementEdit()
    }
    if (editing == null) {
        ComposerSendConfirmation(viewModel = viewModel, onClose = onClose)
    } else {
        ComposerSaveConfirmation(viewModel = viewModel, announcementId = editing.id, onClose = onClose)
    }

    val labels = composerLabels(isMassMail, isEdit = editing != null)
    val submit = {
        val expiry = if (!isMassMail && input.hasExpiry) input.expiresAtMillis / 1000 else null
        if (editing != null) {
            viewModel.saveAnnouncement(editing.id, input.title, input.body, expiry)
        } else {
            viewModel.submitComposer(isMassMail, courseId, input.title, input.body, expiry)
        }
    }
    val leave = rememberLeaveConfirmingDiscard(input, status.isSending, onClose)
    StudAppPageBackground(modifier = modifier) {
        // Block the back gesture while a send is in flight so the sheet can't be
        // dismissed mid-roundtrip (mirrors iOS interactiveDismissDisabled).
        BackHandler { leave() }
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                StudAppBackButton(
                    title = stringResource(labels.screenTitle),
                    contentDescription = stringResource(R.string.course_back),
                    onClick = leave,
                    modifier = Modifier.padding(horizontal = Spacing.s, vertical = Spacing.xs),
                )
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = bottomBarInset())
                        .padding(Spacing.l),
                ) {
                    ComposerContextSection(isMassMail = isMassMail, courseTitle = course?.displayTitle)
                    if (draft?.losesFormatting == true) ComposerNote(R.string.announcement_edit_formatting_hint)
                    Spacer(Modifier.height(Spacing.m))
                    ComposerFields(input = input, labels = labels)
                    if (!isMassMail) {
                        Spacer(Modifier.height(Spacing.s))
                        ComposerExpirySection(input, explainDefault = editing != null)
                    }
                    Spacer(Modifier.height(Spacing.m))
                    Button(
                        onClick = submit,
                        enabled = composerSendEnabled(input, isMassMail, status.isSending),
                    ) {
                        Text(stringResource(labels.sendLabel))
                    }
                    status.errorLabel?.let { label ->
                        ComposerError(label, onRetry = submit.takeIf { status.canRetry })
                    }
                }
            }
            if (status.isSending) ComposerSendingOverlay(labels.sendingLabel)
        }
    }
}

/**
 * The announcement editor: [LecturerComposer] started from [announcement],
 * saving with `PATCH /news/{id}`. Usable outside the course screens, e.g.
 * from the announcement feed.
 */
@Composable
fun AnnouncementEditor(
    viewModel: CoursesViewModel,
    announcement: Announcement,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LecturerComposer(
        viewModel = viewModel,
        courseId = announcement.courseId.orEmpty(),
        mode = CoursesViewModel.ComposerMode.Announcement,
        onClose = onClose,
        modifier = modifier,
        editing = announcement,
    )
}

/** Request state of a new message, or of saving the edited announcement [editingId]. */
@Composable
private fun composerStatus(viewModel: CoursesViewModel, editingId: String?): ComposerStatus {
    val sendState by viewModel.announceState.collectAsStateWithLifecycle()
    val editState by viewModel.announcementEditState.collectAsStateWithLifecycle()
    if (editingId == null) {
        return ComposerStatus(
            isSending = sendState is CoursesViewModel.AnnounceState.Sending,
            errorLabel = (sendState as? CoursesViewModel.AnnounceState.Error)?.reason?.let(::lecturerSendErrorLabel),
            canRetry = false,
        )
    }
    val failure = (editState as? CoursesViewModel.AnnouncementEditState.SaveFailed)?.takeIf { it.id == editingId }
    return ComposerStatus(
        isSending = (editState as? CoursesViewModel.AnnouncementEditState.Saving)?.id == editingId,
        errorLabel = failure?.reason?.let(::announcementEditErrorLabel),
        canRetry = failure?.reason == AnnouncementEditError.Network,
    )
}

/** Failure line under the send button, with a retry for a passing network problem. */
@Composable
private fun ComposerError(@StringRes label: Int, onRetry: (() -> Unit)?) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.bodySmall,
        color = studAppColors().dangerOnSurface,
        modifier = Modifier
            .padding(top = Spacing.xs)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
    if (onRetry != null) {
        TextButton(onClick = onRetry) { Text(stringResource(R.string.announcement_retry)) }
    }
}

/** A secondary note below the context row. */
@Composable
private fun ComposerNote(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.bodySmall,
        color = studAppColors().onSurfaceVariant,
        modifier = Modifier.padding(top = Spacing.s),
    )
}

/**
 * Shows a toast and closes the editor once its changes are saved. Listens to
 * the one-shot event for [announcementId] only.
 */
@Composable
private fun ComposerSaveConfirmation(
    viewModel: CoursesViewModel,
    announcementId: String,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(viewModel, announcementId) {
        viewModel.announcementEditDone.collect { done ->
            if (done.id == announcementId && done.outcome == CoursesViewModel.AnnouncementEditOutcome.Saved) {
                Toast.makeText(context, resources.getString(R.string.announcement_edit_saved), Toast.LENGTH_SHORT)
                    .show()
                close()
            }
        }
    }
}

/** Resolves the course for the composer from the loaded list, or null. */
@Composable
private fun resolveCourse(viewModel: CoursesViewModel, courseId: String): Course? {
    val state = viewModel.uiState.collectAsStateWithLifecycle().value
    return (state as? CoursesUiState.Loaded)?.courses?.find { it.id == courseId }
}

/**
 * Shows the delivery toast and closes the composer once a send succeeds.
 * Listens to the one-shot event, not to a state: only a send this composer
 * started can close it.
 */
@Composable
private fun ComposerSendConfirmation(
    viewModel: CoursesViewModel,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    // Localised text read through the composition's resources, so it follows a
    // locale or configuration change; the context is only used for the toast.
    val resources = LocalResources.current
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(viewModel) {
        viewModel.announceSent.collect { sent ->
            val count = sent.recipientCount
            val message = if (count != null) {
                resources.getQuantityString(R.plurals.course_send_success_count, count, count)
            } else {
                resources.getString(R.string.course_send_success)
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            close()
        }
    }
}

/** Pinned context row: mode icon + a hint and the course title for grounding. */
@Composable
private fun ComposerContextSection(isMassMail: Boolean, courseTitle: String?) {
    val colors = studAppColors()
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = if (isMassMail) Icons.AutoMirrored.Filled.Send else Icons.Default.Campaign,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(Spacing.s))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(
                    if (isMassMail) R.string.course_massmail_hint else R.string.course_announcement_hint,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onBackground,
            )
            courseTitle?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Subject + body fields. */
@Composable
private fun ComposerFields(input: ComposerInput, labels: ComposerLabels) {
    OutlinedTextField(
        value = input.title,
        onValueChange = { input.title = it },
        label = { Text(stringResource(labels.subjectLabel)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(Spacing.s))
    OutlinedTextField(
        value = input.body,
        onValueChange = { input.body = it },
        label = { Text(stringResource(R.string.course_announcement_body_label)) },
        minLines = 5,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Announcement expiry: a visible-until toggle and (when on) a date picker. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComposerExpirySection(input: ComposerInput, explainDefault: Boolean) {
    val colors = studAppColors()
    var showDatePicker by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.course_announcement_expiry_toggle),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onBackground,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = input.hasExpiry,
            onCheckedChange = { input.hasExpiry = it },
        )
    }
    if (input.hasExpiry) {
        val dateFmt = rememberDateFormat(LocalizedDateFormat.Style.DATE)
        TextButton(onClick = { showDatePicker = true }) {
            Text(
                stringResource(
                    R.string.course_announcement_expiry_date,
                    dateFmt.formatEpochMillis(input.expiresAtMillis),
                ),
            )
        }
        Text(
            text = stringResource(R.string.course_announcement_expiry_footer),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
    if (!input.hasExpiry && explainDefault) {
        Text(
            text = stringResource(R.string.announcement_edit_expiry_default),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
    if (showDatePicker) {
        ComposerDatePicker(
            initialMillis = input.expiresAtMillis,
            onDismiss = { showDatePicker = false },
            onPick = {
                input.expiresAtMillis = it
                showDatePicker = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComposerDatePicker(initialMillis: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = initialMillis,
        // Past dates make no sense for an expiry; clamp to today onwards.
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val cutoff = System.currentTimeMillis() - 24L * 3_600 * 1_000
                return utcTimeMillis >= cutoff
            }
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { pickerState.selectedDateMillis?.let(onPick) ?: onDismiss() },
            ) { Text(stringResource(R.string.course_announcement_expiry_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.course_cancel))
            }
        },
    ) {
        DatePicker(state = pickerState)
    }
}

/** Full-screen scrim with a spinner + label shown while the send is in flight. */
@Composable
private fun ComposerSendingOverlay(@StringRes labelRes: Int) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.2f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(studAppColors().backgroundSecondary)
                .padding(Spacing.l),
        ) {
            CircularProgressIndicator(color = studAppColors().accent)
            Spacer(Modifier.height(Spacing.m))
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.bodyMedium,
                color = studAppColors().onBackground,
            )
        }
    }
}

/** String resources for the composer, selected by mode (mass-mail vs announcement). */
private data class ComposerLabels(
    @StringRes val screenTitle: Int,
    @StringRes val subjectLabel: Int,
    @StringRes val sendLabel: Int,
    @StringRes val sendingLabel: Int,
)

private fun composerLabels(isMassMail: Boolean, isEdit: Boolean): ComposerLabels = if (isMassMail) {
    ComposerLabels(
        R.string.course_write_massmail,
        R.string.course_massmail_subject_label,
        R.string.course_massmail_send,
        R.string.course_massmail_sending,
    )
} else if (isEdit) {
    ComposerLabels(
        R.string.announcement_edit_title,
        R.string.course_announcement_title_label,
        R.string.announcement_edit_save,
        R.string.announcement_edit_saving,
    )
} else {
    ComposerLabels(
        R.string.course_write_announcement,
        R.string.course_announcement_title_label,
        R.string.course_announcement_send,
        R.string.course_announcement_sending,
    )
}

/** Maps a send-failure reason to its composer error string (mirrors iOS mapError). */
@StringRes
private fun lecturerSendErrorLabel(reason: LecturerSendError): Int = when (reason) {
    LecturerSendError.NotALecturer -> R.string.course_send_error_not_lecturer
    LecturerSendError.RateLimited -> R.string.course_send_error_rate_limited
    LecturerSendError.Network -> R.string.course_send_error_network
}

/**
 * Title and body are required; an edit also needs a change – Stud.IP records
 * the saving user as the author, so an unchanged save is not harmless.
 */
private fun composerSendEnabled(input: ComposerInput, isMassMail: Boolean, isSending: Boolean): Boolean {
    if (input.title.isBlank() || input.body.isBlank()) return false
    if (isSending || !input.hasChanges()) return false
    if (!isMassMail && input.hasExpiry && input.expiresAtMillis <= 0L) return false
    return true
}

/** Maps an edit failure to its composer or dialog text. */
@StringRes
internal fun announcementEditErrorLabel(reason: AnnouncementEditError): Int = when (reason) {
    AnnouncementEditError.Forbidden -> R.string.announcement_edit_error_forbidden
    AnnouncementEditError.NotFound -> R.string.announcement_edit_error_not_found
    AnnouncementEditError.Rejected -> R.string.announcement_edit_error_rejected
    AnnouncementEditError.Network -> R.string.announcement_edit_error_network
}

/**
 * Leaving the composer: blocked while sending; with unsaved changes it asks
 * first (as on iOS); an empty or unchanged draft just closes.
 */
@Composable
private fun rememberLeaveConfirmingDiscard(input: ComposerInput, isSending: Boolean, onClose: () -> Unit): () -> Unit {
    var confirmDiscard by remember { mutableStateOf(false) }
    if (confirmDiscard) {
        DiscardDraftDialog(
            onDiscard = {
                confirmDiscard = false
                onClose()
            },
            onKeep = { confirmDiscard = false },
        )
    }
    return {
        when {
            isSending -> Unit
            input.hasChanges() -> confirmDiscard = true
            else -> onClose()
        }
    }
}

@Composable
private fun DiscardDraftDialog(onDiscard: () -> Unit, onKeep: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text(stringResource(R.string.composer_discard_title)) },
        confirmButton = {
            TextButton(onClick = onDiscard) {
                Text(stringResource(R.string.composer_discard_confirm), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onKeep) { Text(stringResource(R.string.composer_discard_keep)) } },
    )
}
