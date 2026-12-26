// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.studapp2.open.core.domain.courseware.AreaOutline
import de.studapp2.open.core.domain.courseware.AreaTarget
import de.studapp2.open.core.domain.courseware.CoursewareBlock
import de.studapp2.open.core.domain.courseware.CoursewareFileKind
import de.studapp2.open.core.domain.courseware.GalleryPicture
import de.studapp2.open.core.domain.courseware.ImageMapArea
import de.studapp2.open.core.domain.courseware.ImageMapLayout
import de.studapp2.open.ui.components.AuthorColor
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.rememberReduceMotion
import de.studapp2.open.ui.theme.studAppColors

// Chart, gallery, dialog cards, before/after comparison, image map and
// canvas, drawn natively. Pictures come from Stud.IP's file store through
// the same loader as the pictures of text blocks; nothing is loaded from
// another server. Same layout as on iOS.

// ── Picture from the file store ─────────────────────────────────────────────

/**
 * A picture of the instance, filling its frame once loaded. [columns] is how
 * many share the width of the screen, so none is decoded larger than it shows.
 */
@Composable
internal fun FilePicture(
    fileId: String,
    handlers: BlockHandlers,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    columns: Int = 1,
) {
    val widthPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() } / columns
    var picture by remember(fileId) { mutableStateOf<Bitmap?>(handlers.images?.cached(fileId, widthPx)) }
    var failed by remember(fileId) { mutableStateOf(handlers.images == null) }
    LaunchedEffect(fileId, handlers.images) {
        val loader = handlers.images ?: return@LaunchedEffect
        if (picture == null) {
            picture = loader.load(fileId, widthPx)
            failed = picture == null
        }
    }
    val shown = picture
    if (shown != null) {
        Image(shown.asImageBitmap(), contentDescription = null, contentScale = contentScale, modifier = modifier)
    } else {
        Box(
            modifier.aspectRatio(PLACEHOLDER_RATIO).background(studAppColors().backgroundSecondary),
            contentAlignment = Alignment.Center,
        ) {
            if (failed) {
                Icon(Icons.Outlined.Image, contentDescription = null, tint = studAppColors().onSurfaceVariant)
            } else {
                CircularProgressIndicator(Modifier.size(24.dp))
            }
        }
    }
}

private const val PLACEHOLDER_RATIO = 4f / 3f

// ── Chart ───────────────────────────────────────────────────────────────────

@Composable
internal fun ChartBlock(block: CoursewareBlock.Chart) {
    val colors = studAppColors()
    val label = if (block.heading.isEmpty()) {
        stringResource(R.string.courseware_type_chart)
    } else {
        stringResource(R.string.courseware_chart_label, block.heading)
    }
    val summary = block.entries.joinToString(", ") { "${it.label}: ${formatValue(it.value)}" }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        if (block.heading.isNotEmpty()) {
            Text(
                block.heading,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.onBackground,
                modifier = Modifier.semantics { heading() },
            )
        }
        CoursewareChartCanvas(
            block,
            Modifier
                .fillMaxWidth()
                .height(if (block.kind.isRound) 240.dp else 260.dp)
                .clearAndSetSemantics { contentDescription = "$label. $summary" },
        )
        if (block.kind.isRound) ChartLegend(block)
    }
}

@Composable
private fun ChartLegend(block: CoursewareBlock.Chart) {
    val colors = studAppColors()
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        block.entries.forEach { entry ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(chartFill(entry.color)))
                Spacer(Modifier.width(Spacing.s))
                Text(
                    entry.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onBackground,
                    modifier = Modifier.weight(1f),
                )
                Text(formatValue(entry.value), style = MaterialTheme.typography.bodyMedium, color = colors.onBackground)
            }
        }
    }
}

/** Fills as the web draws them: the colour at 60 percent. */
internal fun chartFill(hex: String): Color = AuthorColor.plain(hex, Color.Gray).copy(alpha = CHART_ALPHA)

internal fun formatValue(value: Double): String =
    if (value == Math.rint(value)) value.toLong().toString() else value.toString()

private const val CHART_ALPHA = 0.6f

// ── Gallery ─────────────────────────────────────────────────────────────────

@Composable
internal fun GalleryBlock(block: CoursewareBlock.Gallery, handlers: BlockHandlers) {
    if (block.grid) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            block.pictures.take(MAX_GRID_PICTURES).chunked(GRID_COLUMNS).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    row.forEach { picture ->
                        Column(Modifier.weight(1f)) {
                            FilePicture(
                                picture.id,
                                handlers,
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(Radius.button))
                                    .clickable(onClickLabel = picture.name) { openPicture(picture, handlers) }
                                    .semantics { contentDescription = pictureLabel(picture) },
                                ContentScale.Crop,
                                columns = GRID_COLUMNS,
                            )
                            GalleryCaption(block, picture)
                        }
                    }
                    repeat(GRID_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (block.pictures.size > MAX_GRID_PICTURES) TruncatedNote(handlers.openWeb)
        }
    } else {
        GalleryCarousel(block, handlers)
    }
}

@Composable
private fun GalleryCarousel(block: CoursewareBlock.Gallery, handlers: BlockHandlers) {
    val pager = rememberPagerState { block.pictures.size }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(260.dp)
                .clip(RoundedCornerShape(Radius.card))
                .background(studAppColors().backgroundSecondary),
        ) {
            GalleryPages(block, handlers, pager)
            if (block.pictures.size > 1) {
                PageDots(
                    count = block.pictures.size,
                    current = pager.currentPage,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = Spacing.s),
                )
            }
        }
        GalleryCaption(block, block.pictures[pager.currentPage])
    }
}

@Composable
private fun GalleryPages(
    block: CoursewareBlock.Gallery,
    handlers: BlockHandlers,
    pager: androidx.compose.foundation.pager.PagerState,
) {
    HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
        val picture = block.pictures[page]
        val position = stringResource(R.string.courseware_gallery_position, page + 1, block.pictures.size)
        FilePicture(
            picture.id,
            handlers,
            Modifier
                .fillMaxSize()
                .clickable { openPicture(picture, handlers) }
                .semantics {
                    contentDescription = pictureLabel(picture)
                    stateDescription = position
                },
        )
    }
}

/** Which picture shows, as dots over its lower edge; TalkBack hears the position on the picture itself. */
@Composable
private fun PageDots(count: Int, current: Int, modifier: Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = DOTS_BACKDROP_ALPHA))
            .padding(horizontal = Spacing.s, vertical = Spacing.xs)
            .clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(DOT_GAP),
    ) {
        repeat(count) { index ->
            Box(
                Modifier
                    .size(DOT_SIZE)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = if (index == current) 1f else DOT_IDLE_ALPHA)),
            )
        }
    }
}

private val DOT_SIZE = 7.dp
private val DOT_GAP = 7.dp
private const val DOT_IDLE_ALPHA = 0.45f
private const val DOTS_BACKDROP_ALPHA = 0.25f

@Composable
private fun GalleryCaption(block: CoursewareBlock.Gallery, picture: GalleryPicture) {
    if (block.showsNames && picture.name.isNotEmpty()) {
        Text(
            picture.name,
            style = MaterialTheme.typography.bodySmall,
            color = studAppColors().onBackground,
            maxLines = 2,
        )
    }
    if (block.showsDescriptions && picture.description.isNotEmpty()) {
        Text(picture.description, style = MaterialTheme.typography.bodySmall, color = studAppColors().onSurfaceVariant)
    }
}

private fun pictureLabel(picture: GalleryPicture): String =
    if (picture.description.isEmpty()) picture.name else "${picture.name}, ${picture.description}"

private fun openPicture(picture: GalleryPicture, handlers: BlockHandlers) =
    handlers.openFile(picture.id, CoursewareFileKind.Document)

private const val GRID_COLUMNS = 3

/** Most pictures a grid shows, as they are all in memory at once; the web has the rest. */
private const val MAX_GRID_PICTURES = 60

// ── Dialog cards ────────────────────────────────────────────────────────────

/** One card at a time; tapping turns it over, the buttons move between cards. */
@Composable
internal fun DialogCardsBlock(block: CoursewareBlock.DialogCards, handlers: BlockHandlers) {
    var index by remember(block.id) { mutableIntStateOf(0) }
    var showsBack by remember(block.id) { mutableStateOf(false) }
    val reduceMotion = rememberReduceMotion()
    val rotation by animateFloatAsState(
        if (showsBack) HALF_TURN else 0f,
        animationSpec = if (reduceMotion) snap() else tween(FLIP_MILLIS),
        label = "card",
    )
    val card = block.cards[index.coerceIn(0, block.cards.lastIndex)]
    val flipLabel = stringResource(R.string.courseware_cards_flip)
    val side = stringResource(if (showsBack) R.string.courseware_cards_back else R.string.courseware_cards_front)
    val flip = { showsBack = !showsBack }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        Box(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    rotationY = rotation
                    cameraDistance = CAMERA * density
                }
                .clickable(onClickLabel = flipLabel, onClick = flip)
                .clearAndSetSemantics {
                    contentDescription = if (showsBack) card.backText else card.frontText
                    stateDescription = side
                    role = Role.Button
                    customActions = listOf(
                        CustomAccessibilityAction(flipLabel) {
                            flip()
                            true
                        },
                    )
                },
        ) {
            val back = rotation > HALF_TURN / 2
            CardFace(
                text = if (back) card.backText else card.frontText,
                image = if (back) card.backImage else card.frontImage,
                handlers = handlers,
                // The back is drawn mirrored so it reads the right way round.
                modifier = Modifier.graphicsLayer { rotationY = if (back) HALF_TURN else 0f },
            )
        }
        if (block.cards.size > 1) {
            CardNavigation(index, block.cards.size) { next ->
                showsBack = false
                index = next
            }
        }
    }
}

@Composable
private fun CardFace(text: String, image: String?, handlers: BlockHandlers, modifier: Modifier) {
    val colors = studAppColors()
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(min = 200.dp)
            .clip(RoundedCornerShape(Radius.card))
            .background(colors.backgroundSecondary)
            .border(1.dp, colors.separator, RoundedCornerShape(Radius.card))
            .padding(Spacing.l),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.m, Alignment.CenterVertically),
    ) {
        image?.let {
            FilePicture(it, handlers, Modifier.heightIn(max = 220.dp).clip(RoundedCornerShape(Radius.button)))
        }
        Text(
            text,
            style = MaterialTheme.typography.titleLarge,
            color = colors.onBackground,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun CardNavigation(index: Int, count: Int, onMove: (Int) -> Unit) {
    val colors = studAppColors()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onMove(index - 1) }, enabled = index > 0) {
            Icon(
                Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                contentDescription = stringResource(R.string.courseware_cards_previous),
                tint = colors.accentOnSoft,
            )
        }
        Text(
            stringResource(R.string.courseware_cards_position, index + 1, count),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { onMove(index + 1) }, enabled = index < count - 1) {
            Icon(
                Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = stringResource(R.string.courseware_cards_next),
                tint = colors.accentOnSoft,
            )
        }
    }
}

private const val HALF_TURN = 180f
private const val FLIP_MILLIS = 400
private const val CAMERA = 12f

// ── Before / after ──────────────────────────────────────────────────────────

/** The picture after, with the picture before laid over it up to the handle. */
@Composable
internal fun ComparisonBlock(block: CoursewareBlock.Comparison, handlers: BlockHandlers) {
    var share by remember(block.id) { mutableFloatStateOf(HALF) }
    val label = stringResource(R.string.courseware_comparison_label)
    val value = stringResource(R.string.courseware_comparison_value, (share * PERCENT).toInt())
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .aspectRatio(PLACEHOLDER_RATIO)
            .clip(RoundedCornerShape(Radius.card))
            .pointerInput(block.id) {
                detectHorizontalDragGestures { change, _ ->
                    share = (change.position.x / size.width).coerceIn(0f, 1f)
                }
            }
            .clearAndSetSemantics {
                contentDescription = label
                stateDescription = value
                progressBarRangeInfo = ProgressBarRangeInfo(share, 0f..1f)
                setProgress { target ->
                    share = target.coerceIn(0f, 1f)
                    true
                }
            },
    ) {
        val width = maxWidth
        FilePicture(block.after, handlers, Modifier.fillMaxSize(), ContentScale.Crop)
        FilePicture(
            block.before,
            handlers,
            Modifier.fillMaxSize().drawWithContent {
                drawContext.canvas.save()
                drawContext.canvas.clipRect(0f, 0f, size.width * share, size.height)
                drawContent()
                drawContext.canvas.restore()
            },
            ContentScale.Crop,
        )
        Box(Modifier.offset(x = width * share - 1.5.dp).width(3.dp).fillMaxSize().background(Color.White))
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .offset(x = width * share - 16.dp)
                .size(32.dp)
                .clip(CircleShape)
                .background(Color.White),
        )
        Row(Modifier.fillMaxWidth().padding(Spacing.s)) {
            ComparisonLabel(stringResource(R.string.courseware_comparison_before))
            Spacer(Modifier.weight(1f))
            ComparisonLabel(stringResource(R.string.courseware_comparison_after))
        }
    }
}

@Composable
private fun ComparisonLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = Color.White,
        modifier = Modifier.background(Color.Black.copy(alpha = LABEL_SCRIM), RoundedCornerShape(4.dp)).padding(4.dp),
    )
}

private const val HALF = 0.5f
private const val PERCENT = 100
private const val LABEL_SCRIM = 0.5f

// ── Image map ───────────────────────────────────────────────────────────────

/** The picture with its areas drawn on top; each area with a target is a button. */
@Composable
internal fun ImageMapBlock(block: CoursewareBlock.ImageMap, handlers: BlockHandlers) {
    BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.button))) {
        val scale = maxWidth.value / ImageMapLayout.CANVAS_WIDTH.toFloat()
        FilePicture(block.image, handlers, Modifier.fillMaxWidth(), ContentScale.FillWidth)
        block.areas.forEach { area -> ImageMapAreaView(area, scale, handlers) }
    }
}

@Composable
private fun ImageMapAreaView(area: ImageMapArea, scale: Float, handlers: BlockHandlers) {
    val box = bounds(area.outline).map { (it * scale).dp }
    val shape = if (area.outline is AreaOutline.Rect) RoundedCornerShape(0.dp) else CircleShape
    val open = areaAction(area.target, handlers)
    val name = area.title.ifEmpty { area.text }
    val placed = Modifier
        .offset(x = box[0], y = box[1])
        .size(width = box[2], height = box[3])
        .clip(shape)
        .background(area.fill?.let { AuthorColor.plain(it, Color.Transparent) } ?: Color.Transparent)
    val modifier = if (open != null) {
        placed.clickable(onClickLabel = name, onClick = open).semantics { contentDescription = name }
    } else {
        placed.clearAndSetSemantics { if (area.text.isNotEmpty()) contentDescription = area.text }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (area.text.isNotEmpty()) {
            Text(
                area.text,
                color = AuthorColor.plain(area.textColor, Color.Black),
                fontSize = (TEXT_SIZE * scale).coerceAtLeast(MIN_TEXT_SIZE).sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
        }
    }
}

/** What tapping an area does: open its address or its page; null when the app cannot open its target. */
internal fun areaAction(target: AreaTarget, handlers: BlockHandlers): (() -> Unit)? = when (target) {
    is AreaTarget.External -> {
        { handlers.openExternal(target.url) }
    }
    is AreaTarget.Page -> if (handlers.tree?.contains(target.id) == true) {
        { handlers.openPage(target.id) }
    } else {
        null
    }
    AreaTarget.None -> null
}

/** The bounding box `(x, y, width, height)` of an outline in canvas space. */
internal fun bounds(outline: AreaOutline): List<Float> = when (outline) {
    is AreaOutline.Rect -> listOf(outline.x, outline.y, outline.width, outline.height)
    is AreaOutline.Circle -> listOf(
        outline.centerX - outline.radius,
        outline.centerY - outline.radius,
        2 * outline.radius,
        2 * outline.radius,
    )
    is AreaOutline.Ellipse -> listOf(
        outline.centerX - outline.radiusX,
        outline.centerY - outline.radiusY,
        2 * outline.radiusX,
        2 * outline.radiusY,
    )
}.map { it.toFloat() }

private const val TEXT_SIZE = 14f
private const val MIN_TEXT_SIZE = 8f

// ── Canvas ──────────────────────────────────────────────────────────────────

/** The canvas's title and background; drawing happens in the web. */
@Composable
internal fun CanvasBlock(block: CoursewareBlock.Canvas, handlers: BlockHandlers) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        if (block.heading.isNotEmpty()) {
            Text(
                block.heading,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = studAppColors().onBackground,
                modifier = Modifier.semantics { heading() },
            )
        }
        block.image?.let {
            FilePicture(
                it,
                handlers,
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.button)),
                ContentScale.FillWidth,
            )
        }
        FallbackRow(blockName(block), onOpen = handlers.openWeb)
    }
}
