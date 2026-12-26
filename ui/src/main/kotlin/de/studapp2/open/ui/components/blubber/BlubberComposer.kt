// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components.blubber

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.isLargeTextScale
import de.studapp2.open.ui.theme.studAppColors

/**
 * Message input at the bottom of a channel: a field that grows with the text
 * and a send button that always carries a word, never an icon alone.
 *
 * The inactive send button keeps full-strength secondary lettering on the
 * plain surface instead of being faded out – a dimmed label misses the
 * contrast minimum, and "inactive" reads just as clearly from colour and
 * weight. At large type sizes the two stack, so neither the text being
 * written nor the caption of the button has to give way.
 *
 * @param text Current draft.
 * @param onTextChange Called as the user types.
 * @param placeholder Localised hint inside the empty field.
 * @param sendLabel Localised caption of the send button.
 * @param onSend Sends the draft.
 * @param modifier Layout modifier.
 * @param enabled Whether sending is possible at all, e.g. a read-only channel.
 * @param isSending Whether the last text is still on its way: the field stays
 *   usable, so typing goes on, but nothing can be sent a second time.
 */
@Composable
fun BlubberComposer(
    text: String,
    onTextChange: (String) -> Unit,
    placeholder: String,
    sendLabel: String,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isSending: Boolean = false,
) {
    val colors = studAppColors()
    val canSend = enabled && !isSending && text.isNotBlank()
    val shell = modifier
        .fillMaxWidth()
        .background(colors.background)
        .padding(horizontal = Spacing.l, vertical = Spacing.s)
    if (isLargeTextScale()) {
        Column(shell, verticalArrangement = Arrangement.spacedBy(Spacing.s), horizontalAlignment = Alignment.End) {
            BlubberComposerField(text, onTextChange, placeholder, enabled, Modifier.fillMaxWidth())
            BlubberSendButton(sendLabel, onSend, canSend, Modifier)
        }
    } else {
        Row(shell, Arrangement.spacedBy(Spacing.s), Alignment.Bottom) {
            BlubberComposerField(text, onTextChange, placeholder, enabled, Modifier.weight(1f))
            BlubberSendButton(sendLabel, onSend, canSend, Modifier)
        }
    }
}

@Composable
private fun BlubberComposerField(
    text: String,
    onTextChange: (String) -> Unit,
    placeholder: String,
    enabled: Boolean,
    modifier: Modifier,
) {
    val colors = studAppColors()
    val style = MaterialTheme.typography.bodyLarge
    BasicTextField(
        value = text,
        onValueChange = onTextChange,
        // The placeholder goes with the first letter; the field keeps its name.
        modifier = modifier.semantics { contentDescription = placeholder },
        enabled = enabled,
        textStyle = style.copy(color = colors.onBackground),
        cursorBrush = SolidColor(colors.accent),
        maxLines = MAX_INPUT_LINES,
        decorationBox = { field ->
            // A filled surface without an outline, like the rest of the
            // app's inputs; the placeholder sits where the text will start.
            Box(
                Modifier
                    .clip(RoundedCornerShape(Radius.card))
                    .background(colors.backgroundSecondary)
                    .padding(horizontal = Spacing.m, vertical = Spacing.s),
            ) {
                if (text.isEmpty()) {
                    Text(
                        placeholder,
                        style = style,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
                field()
            }
        },
    )
}

@Composable
private fun BlubberSendButton(
    sendLabel: String,
    onSend: () -> Unit,
    canSend: Boolean,
    modifier: Modifier,
) {
    val colors = studAppColors()
    Button(
        onClick = onSend,
        enabled = canSend,
        shape = RoundedCornerShape(Radius.button),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.accent,
            contentColor = Color.White,
            disabledContainerColor = colors.backgroundSecondary,
            disabledContentColor = colors.onSurfaceVariant,
        ),
        contentPadding = PaddingValues(horizontal = Spacing.m),
        modifier = modifier.defaultMinSize(minHeight = HitTarget.minimum),
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.Send,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(Spacing.xs))
        Text(text = sendLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

private const val MAX_INPUT_LINES = 6
