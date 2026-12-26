// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.messages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * "An": the chosen recipients as chips, the search field, then either a
 * status line (searching, too short, no matches) or the suggestions, each
 * with name and username. Footer: the three-character rule.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecipientSection(draft: ComposeDraft, search: RecipientSearchUi, focusRequester: FocusRequester) {
    FormSection(
        header = stringResource(R.string.compose_recipients_header),
        footer = stringResource(R.string.compose_recipients_footer),
    ) {
        if (draft.recipients.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                draft.recipients.forEach { RecipientChip(it, onRemove = { draft.remove(it) }) }
            }
            FormDivider()
        }
        val searchLabel = stringResource(R.string.compose_recipient_search_a11y)
        FormTextField(
            value = search.query,
            onValueChange = search.onQueryChange,
            placeholder = stringResource(R.string.compose_recipient_hint),
            modifier = Modifier.focusRequester(focusRequester).semantics { contentDescription = searchLabel },
            singleLine = true,
            capitalization = KeyboardCapitalization.None,
            autoCorrect = false,
        )
        RecipientSuggestions(search = search, chosen = draft.recipients)
    }
}

/** Status line or suggestion rows under the search field. */
@Composable
private fun RecipientSuggestions(search: RecipientSearchUi, chosen: List<UserProfile>) {
    val typed = search.query.trim()
    val state = search.state
    val current = state.query == typed
    when {
        typed.isEmpty() -> Unit
        current && state.searching ->
            SearchStatus(stringResource(R.string.compose_recipients_searching), spinner = true)
        typed.length < MIN_RECIPIENT_QUERY -> SearchStatus(stringResource(R.string.compose_recipients_too_short))
        !current -> Unit
        state.failed -> SearchStatus(stringResource(R.string.compose_recipients_failed))
        else -> {
            val shown = state.results.filter { user -> chosen.none { it.id == user.id } }
            if (shown.isEmpty()) SearchStatus(stringResource(R.string.compose_recipients_no_results))
            shown.forEach { SuggestionRow(it, onClick = { search.onAdd(it) }) }
        }
    }
}

@Composable
private fun SearchStatus(text: String, spinner: Boolean = false) {
    val colors = studAppColors()
    FormDivider()
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = HitTarget.minimum),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        if (spinner) {
            val inspection = LocalInspectionMode.current
            val modifier = Modifier.size(16.dp)
            if (inspection) {
                CircularProgressIndicator(progress = { 0.7f }, modifier = modifier, strokeWidth = 2.dp)
            } else {
                CircularProgressIndicator(modifier = modifier, strokeWidth = 2.dp)
            }
        }
        Text(text, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
    }
}

/** One suggestion: full name, the username below in caption size. */
@Composable
private fun SuggestionRow(user: UserProfile, onClick: () -> Unit) {
    val colors = studAppColors()
    FormDivider()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = HitTarget.minimum)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.messages_compose_add_recipient_a11y),
                onClick = onClick,
            )
            .padding(vertical = Spacing.xs),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(user.fullName, style = MaterialTheme.typography.bodyLarge, color = colors.onBackground)
        if (user.username.isNotBlank()) {
            Text(user.username, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
    }
}

/** Capsule with the name and a remove cross; the cross's touch target reaches beyond the capsule. */
@Composable
private fun RecipientChip(user: UserProfile, onRemove: () -> Unit) {
    val colors = studAppColors()
    val removeLabel = stringResource(R.string.compose_recipient_clear, user.fullName)
    Box(contentAlignment = Alignment.CenterEnd) {
        Row(
            modifier = Modifier
                .heightIn(min = CHIP_HEIGHT)
                .background(colors.accent.copy(alpha = CHIP_ALPHA), CircleShape)
                .padding(horizontal = Spacing.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            Text(
                user.fullName,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Icon(
                Icons.Filled.Close,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
        }
        Box(
            Modifier
                .size(HitTarget.minimum)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onRemove)
                .semantics { contentDescription = removeLabel },
        )
    }
}

/** Brand tint of a recipient chip (iOS: brand at 10 %). */
private const val CHIP_ALPHA = 0.10f

private val CHIP_HEIGHT = 36.dp

/** "Betreff": one line, placeholder "Worum geht es?". */
@Composable
internal fun SubjectSection(draft: ComposeDraft) {
    FormSection(header = stringResource(R.string.compose_subject_header)) {
        FormTextField(
            value = draft.subject,
            onValueChange = { draft.subject = it },
            placeholder = stringResource(R.string.compose_subject_hint),
            singleLine = true,
        )
    }
}

/** "Nachricht": the free text editor, at least 180 dp tall. */
@Composable
internal fun BodySection(draft: ComposeDraft, focusRequester: FocusRequester) {
    val label = stringResource(R.string.compose_body_a11y)
    FormSection(header = stringResource(R.string.compose_body_header)) {
        FormTextField(
            value = draft.body,
            onValueChange = { draft.body = it },
            placeholder = null,
            modifier = Modifier.focusRequester(focusRequester).semantics { contentDescription = label },
            minHeight = BODY_MIN_HEIGHT,
        )
    }
}

private val BODY_MIN_HEIGHT = 180.dp

/**
 * One grouped-form section like the iOS `Form` style: an uppercase caption
 * header, the rows on a rounded card, and an optional footer note.
 */
@Composable
private fun FormSection(header: String, footer: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = studAppColors()
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs + Spacing.xxs)) {
        Text(
            header.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Spacing.l),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.backgroundSecondary, RoundedCornerShape(FORM_RADIUS))
                .border(HAIRLINE, colors.cardHairline, RoundedCornerShape(FORM_RADIUS))
                .padding(horizontal = Spacing.l),
            content = content,
        )
        if (footer != null) {
            Text(
                footer,
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.l),
            )
        }
    }
}

private val FORM_RADIUS = 10.dp
private val HAIRLINE = 0.5.dp

@Composable
private fun FormDivider() {
    HorizontalDivider(thickness = HAIRLINE, color = studAppColors().separator)
}

/** Borderless text field of a form row, with a placeholder in the secondary colour. */
@Composable
private fun FormTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String?,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    minHeight: Dp = HitTarget.minimum,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    autoCorrect: Boolean = true,
) {
    val colors = studAppColors()
    val style = MaterialTheme.typography.bodyLarge.copy(color = colors.onBackground)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().heightIn(min = minHeight),
        textStyle = style,
        singleLine = singleLine,
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = KeyboardOptions(capitalization = capitalization, autoCorrectEnabled = autoCorrect),
        decorationBox = { inner ->
            Box(
                modifier = Modifier.padding(vertical = Spacing.m),
                contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
            ) {
                if (value.isEmpty() && placeholder != null) {
                    Text(placeholder, style = style.copy(color = colors.onSurfaceVariant))
                }
                inner()
            }
        },
    )
}
