// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * One section of a grouped form, like the iOS `Form` the chat sheets use: an
 * uppercase caption, the rows on a rounded card, an optional note below.
 *
 * @param header Caption above the card.
 * @param footer Note below the card.
 * @param footerColor Colour of the note; a warning takes the danger colour.
 * @param content The rows.
 */
@Composable
internal fun BlubberFormSection(
    header: String?,
    footer: String? = null,
    footerColor: Color = Color.Unspecified,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = studAppColors()
    Column(
        modifier = Modifier.padding(horizontal = Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs + Spacing.xxs),
    ) {
        if (header != null) {
            Text(
                text = header.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.l),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(FORM_RADIUS))
                .background(colors.backgroundSecondary)
                .border(HAIRLINE, colors.cardHairline, RoundedCornerShape(FORM_RADIUS)),
            content = content,
        )
        if (footer != null) {
            Text(
                text = footer,
                style = MaterialTheme.typography.labelMedium,
                color = if (footerColor == Color.Unspecified) colors.onSurfaceVariant else footerColor,
                modifier = Modifier.padding(horizontal = Spacing.l),
            )
        }
    }
}

/** Hairline between two rows of a form section, inset like iOS. */
@Composable
internal fun BlubberFormDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = Spacing.l),
        thickness = HAIRLINE,
        color = studAppColors().separator,
    )
}

/**
 * Borderless text field of a form row, with its placeholder in the secondary
 * colour.
 */
@Composable
internal fun BlubberFormTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    minLines: Int,
    maxLines: Int,
    minHeight: Dp = HitTarget.minimum,
    readOnly: Boolean = false,
) {
    val colors = studAppColors()
    val style = MaterialTheme.typography.bodyLarge
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        readOnly = readOnly,
        textStyle = style.copy(color = colors.onBackground),
        cursorBrush = SolidColor(colors.accent),
        minLines = minLines,
        maxLines = maxLines,
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { field ->
            Box(
                Modifier
                    .defaultMinSize(minHeight = minHeight)
                    .padding(horizontal = Spacing.l, vertical = Spacing.m),
            ) {
                if (value.isEmpty()) Text(placeholder, style = style, color = colors.onSurfaceVariant)
                field()
            }
        },
    )
}

/**
 * The people chosen so far, as capsules in a row that scrolls sideways; a tap
 * takes one back out.
 *
 * @param names The chosen people's names.
 * @param removeLabel What a tap does, for screen readers.
 * @param onRemove Takes the person at that position back out; null when the selection is final.
 */
@Composable
internal fun BlubberChosenChips(names: List<String>, removeLabel: String, onRemove: ((Int) -> Unit)?) {
    val colors = studAppColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Spacing.l, vertical = Spacing.s),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        names.forEachIndexed { index, name ->
            val removable = if (onRemove == null) {
                Modifier
            } else {
                // The touch target is higher than the capsule.
                Modifier
                    .heightIn(min = HitTarget.minimum)
                    .clip(CircleShape)
                    .clickable(onClickLabel = removeLabel, role = Role.Button) { onRemove(index) }
                    .wrapContentHeight()
            }
            Row(
                modifier = removable
                    .background(colors.accentSoft, CircleShape)
                    .padding(horizontal = Spacing.s, vertical = Spacing.xxs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onBackground,
                )
                if (onRemove != null) {
                    Spacer(Modifier.width(Spacing.xxs))
                    Icon(
                        imageVector = Icons.Filled.Cancel,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

private val FORM_RADIUS = 10.dp
private val HAIRLINE = 0.5.dp
