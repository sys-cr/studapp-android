// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Topic
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import de.studapp2.open.core.domain.HomeWidgetSetting
import de.studapp2.open.ui.components.FormSheetAction
import de.studapp2.open.ui.components.StudAppFormSheetHeader
import de.studapp2.open.ui.components.StudAppPrimaryButton
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * "Add widget", as on iOS: one switch per widget the organisation can back,
 * in the canonical order, and a way back to the defaults. Turning the Blubber
 * tile off ends the chats on this device, so it asks first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeWidgetAddSheet(
    config: List<HomeWidgetSetting>,
    mensaAvailable: Boolean,
    forumAvailable: Boolean,
    blubberAvailable: Boolean,
    onPersist: (List<HomeWidgetSetting>) -> Unit,
    onBlubberRemoved: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = studAppColors()
    val visible = config.filter { it.visible }.map { it.key }.toSet()
    // The arrangement without the Blubber tile that waits for the confirmation.
    var unconfirmed by remember { mutableStateOf<List<HomeWidgetSetting>?>(null) }
    unconfirmed?.let { arrangement ->
        BlubberRemovalDialog(
            onConfirm = {
                unconfirmed = null
                onPersist(arrangement)
                onBlubberRemoved()
            },
            onDismiss = { unconfirmed = null },
        )
    }
    val persistOrConfirm: (List<HomeWidgetSetting>) -> Unit = { arrangement ->
        val removesBlubber = WIDGET_BLUBBER in visible &&
            arrangement.none { it.key == WIDGET_BLUBBER && it.visible }
        if (removesBlubber) unconfirmed = arrangement else onPersist(arrangement)
    }
    val offered = DEFAULT_HOME_WIDGETS.homeWidgetCatalog(mensaAvailable, forumAvailable, blubberAvailable)
        .map { it.key }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState()) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.l)
                .padding(bottom = Spacing.xl),
        ) {
            StudAppFormSheetHeader(
                title = stringResource(R.string.home_widget_add_title),
                trailing = FormSheetAction(label = stringResource(R.string.home_edit_done), onClick = onDismiss),
            )
            Text(
                text = stringResource(R.string.home_widget_add_section),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.m, bottom = Spacing.xs),
            )
            offered.forEach { key ->
                val on = key in visible
                WidgetSwitchRow(
                    key = key,
                    checked = on,
                    onCheckedChange = { wanted -> persistOrConfirm(config.withVisibility(key, wanted)) },
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.l)
                    .heightIn(min = HitTarget.minimum)
                    .clickable(role = Role.Button) { persistOrConfirm(DEFAULT_HOME_WIDGETS) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = null, tint = colors.dangerOnSurface)
                Text(
                    text = stringResource(R.string.home_widget_add_reset),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.dangerOnSurface,
                    modifier = Modifier.padding(start = Spacing.m),
                )
            }
        }
    }
}

@Composable
private fun WidgetSwitchRow(key: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = studAppColors()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = HitTarget.minimum)
            .clickable(role = Role.Switch) { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(widgetSymbol(key), contentDescription = null, tint = colors.accent)
        Text(
            text = slotTitle(key),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onBackground,
            modifier = Modifier.weight(1f).padding(horizontal = Spacing.m),
        )
        // The row carries the click, so the switch only shows the state.
        Switch(checked = checked, onCheckedChange = null)
    }
}

/**
 * "Arrange Latest": the visible widgets, each in a dashed frame with a handle
 * at its trailing edge. Dragging a handle moves the widget; the widgets
 * themselves do not react while arranging. Screen readers move a widget with
 * the up/down actions instead of dragging.
 */
@Composable
internal fun HomeReorderList(
    keys: List<String>,
    onCommit: (List<String>) -> Unit,
    content: @Composable (String) -> Unit,
) {
    val order = remember(keys) { keys.toMutableStateList() }
    // A drag outlives recompositions, so its callbacks read the latest values.
    val currentOrder by rememberUpdatedState(order)
    val commit by rememberUpdatedState(onCommit)
    val heights = remember { mutableStateMapOf<String, Int>() }
    var dragging by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val gap = with(LocalDensity.current) { Spacing.l.toPx() }
    val moveBy: (String, Int) -> Unit = { key, step ->
        val from = order.indexOf(key)
        val to = from + step
        if (from >= 0 && to in order.indices) {
            order.add(to, order.removeAt(from))
            onCommit(order.toList())
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
        order.forEach { key ->
            // Keyed, so a row that changes places keeps its running drag.
            key(key) {
                val isDragged = key == dragging
                ReorderRow(
                    key = key,
                    canMoveUp = order.indexOf(key) > 0,
                    canMoveDown = order.indexOf(key) < order.lastIndex,
                    onMove = { step -> moveBy(key, step) },
                    modifier = Modifier
                        .zIndex(if (isDragged) 1f else 0f)
                        .graphicsLayer { translationY = if (isDragged) offset else 0f }
                        .onSizeChanged { heights[key] = it.height },
                    handle = Modifier.pointerInput(key) {
                        // A cancelled drag keeps the order it has reached, which is what the list shows.
                        val finish = {
                            dragging = null
                            offset = 0f
                            commit(currentOrder.toList())
                        }
                        detectDragGestures(
                            onDragStart = {
                                dragging = key
                                offset = 0f
                            },
                            onDragEnd = finish,
                            onDragCancel = finish,
                            onDrag = { change, amount ->
                                change.consume()
                                offset += amount.y
                                offset = currentOrder.settle(key, offset, heights, gap)
                            },
                        )
                    },
                    content = { content(key) },
                )
            }
        }
    }
}

/**
 * Moves [key] past a neighbour once it has been dragged over half of that
 * neighbour, and returns the drag offset measured from its new place.
 */
private fun MutableList<String>.settle(key: String, offset: Float, heights: Map<String, Int>, gap: Float): Float {
    var remaining = offset
    while (true) {
        val step = stepFor(key, remaining, heights, gap) ?: return remaining
        val index = indexOf(key)
        val direction = if (step > 0) 1 else -1
        add(index + direction, removeAt(index))
        remaining -= step
    }
}

/** How far [key] travels when it passes the neighbour it is dragged over, or null when it stays. */
private fun List<String>.stepFor(key: String, offset: Float, heights: Map<String, Int>, gap: Float): Float? {
    val index = indexOf(key)
    val neighbour = getOrNull(if (offset > 0) index + 1 else index - 1) ?: return null
    val span = (heights[neighbour] ?: 0) + gap
    return when {
        offset > span / 2 -> span
        offset < -span / 2 -> -span
        else -> null
    }
}

/** Screen-reader actions that move a widget up or down; a null label leaves that one out. */
private fun moveActions(up: String?, down: String?, onMove: (Int) -> Unit): List<CustomAccessibilityAction> =
    listOfNotNull(
        up?.let { label ->
            CustomAccessibilityAction(label) {
                onMove(-1)
                true
            }
        },
        down?.let { label ->
            CustomAccessibilityAction(label) {
                onMove(1)
                true
            }
        },
    )

@Composable
private fun ReorderRow(
    key: String,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (Int) -> Unit,
    modifier: Modifier,
    handle: Modifier,
    content: @Composable () -> Unit,
) {
    val colors = studAppColors()
    val title = slotTitle(key)
    val draggable = stringResource(R.string.home_reorder_draggable)
    val up = stringResource(R.string.home_widget_up)
    val down = stringResource(R.string.home_widget_down)
    Row(
        modifier
            .fillMaxWidth()
            .clearAndSetSemantics {
                contentDescription = title
                stateDescription = draggable
                customActions = moveActions(up.takeIf { canMoveUp }, down.takeIf { canMoveDown }, onMove)
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .weight(1f)
                .drawBehind {
                    val stroke = 1.dp.toPx()
                    val dash = PathEffect.dashPathEffect(floatArrayOf(DASH_ON.toPx(), DASH_OFF.toPx()))
                    drawRoundRect(
                        color = colors.accent.copy(alpha = FRAME_ALPHA),
                        cornerRadius = CornerRadius(FRAME_RADIUS.toPx()),
                        style = Stroke(width = stroke, pathEffect = dash),
                    )
                }
                .padding(Spacing.s)
                // Swallow every touch before the widget sees it.
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                        }
                    }
                },
        ) {
            content()
        }
        Box(
            handle
                .padding(start = Spacing.s)
                .size(HitTarget.minimum),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.DragHandle, contentDescription = null, tint = colors.onSurfaceVariant)
        }
    }
}

/** The bar under the arranged widgets: a one-line hint and "Done". */
@Composable
internal fun HomeReorderBar(onDone: () -> Unit, modifier: Modifier = Modifier) {
    val colors = studAppColors()
    Column(
        modifier
            .fillMaxWidth()
            .background(colors.background.copy(alpha = BAR_ALPHA))
            .padding(horizontal = Spacing.l, vertical = Spacing.s),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.home_reorder_hint),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        StudAppPrimaryButton(text = stringResource(R.string.home_edit_done), onClick = onDone)
    }
}

/** The new full config with the arranged [visibleOrder] first and the hidden widgets after it. */
internal fun List<HomeWidgetSetting>.arranged(visibleOrder: List<String>): List<HomeWidgetSetting> {
    val byKey = associateBy { it.key }
    val front = visibleOrder.mapNotNull { byKey[it] }
    return front + filter { it.key !in visibleOrder }
}

internal fun List<HomeWidgetSetting>.withVisibility(key: String, visible: Boolean) = map {
    if (it.key == key) it.copy(visible = visible) else it
}

/** Title of a widget in the "Add widget" sheet and for screen readers while arranging. */
@Composable
internal fun slotTitle(key: String): String = stringResource(
    when (key) {
        WIDGET_SCHEDULE -> R.string.home_slot_today
        WIDGET_ANNOUNCEMENTS -> R.string.home_slot_announcements
        WIDGET_COURSES -> R.string.home_slot_courses
        WIDGET_FILES -> R.string.home_slot_files
        WIDGET_MESSAGES -> R.string.home_slot_messages
        WIDGET_PINNED -> R.string.home_slot_pinned
        WIDGET_MENSA -> R.string.home_slot_mensa
        WIDGET_FORUM -> R.string.home_slot_forum
        else -> R.string.home_slot_blubber
    },
)

private fun widgetSymbol(key: String): ImageVector = when (key) {
    WIDGET_SCHEDULE -> Icons.Outlined.CalendarToday
    WIDGET_ANNOUNCEMENTS -> Icons.Outlined.Newspaper
    WIDGET_COURSES -> Icons.Outlined.School
    WIDGET_FILES -> Icons.Outlined.Folder
    WIDGET_MESSAGES -> Icons.Outlined.Inbox
    WIDGET_PINNED -> Icons.Outlined.PushPin
    WIDGET_MENSA -> Icons.Outlined.Restaurant
    WIDGET_FORUM -> Icons.Outlined.Topic
    else -> Icons.Outlined.Forum
}

private val DASH_ON = 4.dp
private val DASH_OFF = 3.dp
private const val FRAME_ALPHA = 0.5f
private val FRAME_RADIUS = 12.dp
private const val BAR_ALPHA = 0.94f
