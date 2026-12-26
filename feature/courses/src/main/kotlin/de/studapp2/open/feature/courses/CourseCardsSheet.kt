// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import de.studapp2.open.core.domain.CourseCardSetting
import de.studapp2.open.core.domain.CourseCards
import de.studapp2.open.core.domain.courseCardCatalog
import de.studapp2.open.core.domain.swappedCards
import de.studapp2.open.core.domain.toggledCard
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * Arranging the cards of one course page: move them, switch them off, and
 * decide whether the arrangement is this course's own or the one every other
 * course follows.
 *
 * Every change lands at once as this course's own arrangement – there is no
 * "save", because nothing here could be half done. The two steps that reach
 * other courses ask first, since they throw away what was arranged elsewhere.
 *
 * Moving works with the two buttons of every row, the same way the home
 * widgets are moved, so the same gesture works for everyone and no drag is
 * needed.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun CourseCardsSheet(
    cards: List<CourseCardSetting>,
    catalog: Set<String>,
    hasOwnArrangement: Boolean,
    onPersist: (List<CourseCardSetting>) -> Unit,
    onApplyToAll: (List<CourseCardSetting>) -> Unit,
    onResetCourse: () -> Unit,
    onResetAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = studAppColors()
    var confirmApplyToAll by rememberSaveable { mutableStateOf(false) }
    var confirmResetAll by rememberSaveable { mutableStateOf(false) }

    if (confirmApplyToAll) {
        CardsDialog(
            title = stringResource(R.string.course_cards_apply_all_title),
            message = stringResource(R.string.course_cards_apply_all_message),
            confirm = stringResource(R.string.course_cards_apply_all_confirm),
            onConfirm = {
                confirmApplyToAll = false
                onApplyToAll(cards)
            },
            onDismiss = { confirmApplyToAll = false },
        )
    }
    if (confirmResetAll) {
        CardsDialog(
            title = stringResource(R.string.course_cards_reset_all_title),
            message = stringResource(R.string.course_cards_reset_all_message),
            confirm = stringResource(R.string.course_cards_reset_all_confirm),
            onConfirm = {
                confirmResetAll = false
                onResetAll()
            },
            onDismiss = { confirmResetAll = false },
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState()) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.l)
                .padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            Text(
                stringResource(R.string.course_cards_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onBackground,
            )
            Text(
                stringResource(R.string.course_cards_section),
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant,
            )
            val shown = cards.courseCardCatalog(catalog)
            shown.forEachIndexed { index, card ->
                CourseCardEditRow(
                    title = cardTitle(card.key),
                    visible = card.visible,
                    canMoveUp = index > 0,
                    canMoveDown = index < shown.lastIndex,
                    onMoveUp = { onPersist(cards.swappedCards(card.key, shown[index - 1].key)) },
                    onMoveDown = { onPersist(cards.swappedCards(card.key, shown[index + 1].key)) },
                    onToggle = { onPersist(cards.toggledCard(card.key)) },
                    tag = card.key,
                )
            }
            Text(
                stringResource(R.string.course_cards_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )

            TextButton(
                onClick = { confirmApplyToAll = true },
                modifier = Modifier.testTag("course.cards.apply_all"),
            ) {
                Text(stringResource(R.string.course_cards_apply_all))
            }
            if (hasOwnArrangement) {
                TextButton(
                    onClick = onResetCourse,
                    modifier = Modifier.testTag("course.cards.reset_course"),
                ) {
                    Text(stringResource(R.string.course_cards_reset_course))
                }
            }
            TextButton(
                onClick = { confirmResetAll = true },
                modifier = Modifier.testTag("course.cards.reset_all"),
            ) {
                Text(stringResource(R.string.course_cards_reset_all), color = colors.dangerOnSurface)
            }
            Text(
                stringResource(
                    if (hasOwnArrangement) {
                        R.string.course_cards_scope_own
                    } else {
                        R.string.course_cards_scope_default
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/** One row of the sheet: the card's name, the two moves and the switch. */
@Composable
private fun CourseCardEditRow(
    title: String,
    visible: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggle: () -> Unit,
    tag: String,
) {
    val colors = studAppColors()
    Row(
        Modifier.fillMaxWidth().testTag("course.cards.row.$tag"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            color = if (visible) colors.onBackground else colors.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onMoveUp, enabled = canMoveUp) {
            Icon(
                Icons.Filled.ArrowUpward,
                contentDescription = stringResource(R.string.course_cards_up),
            )
        }
        IconButton(onClick = onMoveDown, enabled = canMoveDown) {
            Icon(
                Icons.Filled.ArrowDownward,
                contentDescription = stringResource(R.string.course_cards_down),
            )
        }
        IconButton(onClick = onToggle) {
            Icon(
                if (visible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                contentDescription = stringResource(
                    if (visible) R.string.course_cards_hide else R.string.course_cards_show,
                ),
            )
        }
    }
}

@Composable
private fun CardsDialog(
    title: String,
    message: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.course_cards_cancel)) }
        },
    )
}

/** The name a card carries in the sheet. */
@Composable
private fun cardTitle(key: String): String = stringResource(
    when (key) {
        CourseCards.DESCRIPTION -> R.string.course_description
        CourseCards.SCHEDULE_PLAN -> R.string.course_schedule_plan
        CourseCards.ANNOUNCEMENTS -> R.string.course_announcements
        CourseCards.LECTURERS -> R.string.course_lecturers
        CourseCards.PARTICIPANTS -> R.string.course_participants
        CourseCards.FILES -> R.string.course_files
        CourseCards.BLUBBER -> R.string.course_cards_chat
        else -> R.string.course_tools
    },
)
