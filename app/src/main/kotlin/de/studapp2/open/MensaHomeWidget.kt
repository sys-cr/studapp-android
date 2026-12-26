// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.ExternalLinkSanitizer
import de.studapp2.open.core.domain.MensaProvider
import de.studapp2.open.core.domain.MensaProviderKind
import de.studapp2.open.core.domain.mensa.Meal
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.ui.components.SectionHeadingGap
import de.studapp2.open.ui.components.StudAppRimSurface
import de.studapp2.open.ui.components.StudAppSectionHeading
import de.studapp2.open.ui.format.LocalizedDateFormat
import de.studapp2.open.ui.format.rememberDateFormat
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Currency

/**
 * Mensa home widget. Renders a swipeable location carousel for an `openmensa`
 * provider, a "Speiseplan öffnen" tile for a `link` provider, and nothing
 * otherwise (capability gating). Platform-parallel to the iOS mensa widget.
 */
@Composable
fun MensaHomeWidget(
    provider: MensaProvider,
    orgId: String,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        provider.kind == MensaProviderKind.OpenMensa && provider.canteenIds.isNotEmpty() ->
            MensaCarousel(canteenIds = provider.canteenIds, orgId = orgId, onOpenUrl = onOpenUrl, modifier = modifier)
        provider.kind == MensaProviderKind.Link && provider.url?.let { ExternalLinkSanitizer.isSafe(it) } == true ->
            MensaLinkTile(url = provider.url!!, onOpenUrl = onOpenUrl, modifier = modifier)
        else -> Unit
    }
}

@Composable
private fun MensaCarousel(canteenIds: List<Int>, orgId: String, onOpenUrl: (String) -> Unit, modifier: Modifier) {
    val mensa: MensaViewModel = koinViewModel()
    val prefs: AppPreferences = koinInject()
    val scope = rememberCoroutineScope()
    // Collected anew on each return to the app, as a timer does not run while the device sleeps.
    val today by remember(mensa) { mensa.days() }.collectAsStateWithLifecycle(initialValue = mensa.today())

    val names by mensa.names.collectAsStateWithLifecycle()
    val menus by mensa.dayMenus.collectAsStateWithLifecycle()
    val staleSince by mensa.staleSince.collectAsStateWithLifecycle()
    val favorites = remember(prefs, orgId) { prefs.favoriteMensaId(orgId) }
    val favorite by favorites.collectAsStateWithLifecycle(initialValue = null)
    val pagerState = rememberPagerState(pageCount = { canteenIds.size })
    var showWeek by remember { mutableStateOf(false) }

    LaunchedEffect(orgId, canteenIds, today) {
        mensa.loadNames(orgId, canteenIds)
        mensa.loadMenus(orgId, canteenIds, listOf(today))
    }

    OpenOnFavorite(favorites, canteenIds, pagerState)

    val currentCanteenId = canteenIds.getOrNull(pagerState.currentPage) ?: canteenIds.first()

    val isFavorite = favorite == currentCanteenId
    MensaTile(
        data = MensaTileData(canteenIds, names, menus, staleSince, today),
        pagerState = pagerState,
        isFavorite = isFavorite,
        actions = MensaTileActions(
            onToggleFavorite = {
                scope.launch {
                    suspendCatching { prefs.setFavoriteMensaId(orgId, currentCanteenId.takeUnless { isFavorite }) }
                }
            },
            onShowWeek = {
                mensa.startWeek()
                showWeek = true
            },
            onOpenUrl = onOpenUrl,
        ),
        modifier = modifier,
    )

    if (showWeek) {
        MensaWeekSheet(
            orgId = orgId,
            canteenIds = canteenIds,
            initialCanteenId = currentCanteenId,
            mensa = mensa,
            onOpenUrl = onOpenUrl,
            onDismiss = { showWeek = false },
        )
    }
}

/** Opens the carousel on the favourite canteen once it has been read; afterwards the pages belong to the user. */
@Composable
internal fun OpenOnFavorite(favorite: Flow<Int?>, canteenIds: List<Int>, pagerState: PagerState) {
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(favorite) {
        if (opened) return@LaunchedEffect
        val index = canteenIds.indexOf(favorite.first())
        if (index >= 0) pagerState.scrollToPage(index)
        opened = true
    }
}

/** What the tile shows: the canteens, their names and today's plans. */
internal data class MensaTileData(
    val canteenIds: List<Int>,
    val names: Map<Int, String>,
    val menus: Map<MensaDayKey, MensaDayUi>,
    /** Days shown from an older copy, to their fetch time (epoch ms). */
    val staleSince: Map<MensaDayKey, Long>,
    val today: LocalDate,
)

/** What the tile can do. */
internal class MensaTileActions(
    val onToggleFavorite: () -> Unit,
    val onShowWeek: () -> Unit,
    /** The external-link path; receives only [OPENMENSA_URL] once it passed the sanitizer. */
    val onOpenUrl: (String) -> Unit,
)

/** The mensa tile: heading, header, today's plan per canteen, page marker and source notice. */
@Composable
internal fun MensaTile(
    data: MensaTileData,
    pagerState: PagerState,
    isFavorite: Boolean,
    actions: MensaTileActions,
    modifier: Modifier = Modifier,
) {
    val canteenIds = data.canteenIds
    val currentCanteenId = canteenIds.getOrNull(pagerState.currentPage) ?: canteenIds.first()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SectionHeadingGap)) {
        StudAppSectionHeading(stringResource(R.string.home_mensa_title))
        StudAppRimSurface(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.m)) {
                MensaHeader(
                    title = data.names[currentCanteenId]?.ifBlank { null } ?: stringResource(R.string.home_mensa_title),
                    isFavorite = isFavorite,
                    onToggleFavorite = actions.onToggleFavorite,
                    onShowWeek = actions.onShowWeek,
                )

                // Carousel.
                HorizontalPager(state = pagerState) { page ->
                    val key = MensaDayKey(canteenIds[page], data.today)
                    Column {
                        MensaCard(data.menus[key] ?: MensaDayUi.Loading)
                        data.staleSince[key]?.let { MensaStaleHint(it, data.today) }
                    }
                }

                if (canteenIds.size > 1) {
                    MensaPageIndicator(page = pagerState.currentPage, count = canteenIds.size)
                }
                MensaSourceNotice(onOpenUrl = actions.onOpenUrl)
            }
        }
    }
}

/** Widget header: location avatar + name + favourite toggle + week button. */
@Composable
private fun MensaHeader(
    title: String,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onShowWeek: () -> Unit,
) {
    val colors = studAppColors()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(36.dp).background(colors.accentSoft, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Restaurant,
                contentDescription = null,
                tint = colors.accentOnSoft,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.size(Spacing.m))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = colors.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onToggleFavorite) {
            Icon(
                if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                contentDescription = stringResource(
                    if (isFavorite) R.string.home_mensa_favorite_remove else R.string.home_mensa_favorite,
                ),
                tint = if (isFavorite) colors.warning else colors.onSurfaceVariant,
            )
        }
        IconButton(onClick = onShowWeek) {
            Icon(
                Icons.Filled.CalendarMonth,
                contentDescription = stringResource(R.string.home_mensa_week_a11y),
                tint = colors.onSurfaceVariant,
            )
        }
    }
}

/** "n / total" page marker – the carousel itself pages by swipe. */
@Composable
private fun MensaPageIndicator(page: Int, count: Int) {
    val colors = studAppColors()
    Spacer(Modifier.height(Spacing.s))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Text(
            text = "${page + 1} / $count",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun MensaCard(state: MensaDayUi, showAllPrices: Boolean = false) {
    val colors = studAppColors()
    Column(Modifier.fillMaxWidth().padding(top = Spacing.s)) {
        when (state) {
            MensaDayUi.Loading -> StatusLine(stringResource(R.string.home_mensa_loading))
            MensaDayUi.Closed -> StatusLine(stringResource(R.string.home_mensa_closed))
            MensaDayUi.NoPlan -> StatusLine(stringResource(R.string.home_mensa_no_plan))
            MensaDayUi.Error -> StatusLine(stringResource(R.string.home_mensa_error))
            is MensaDayUi.Menu -> state.meals.forEachIndexed { i, meal ->
                if (i > 0) {
                    HorizontalDivider(
                        color = colors.separator,
                        modifier = Modifier.padding(vertical = Spacing.m),
                    )
                }
                MealRow(meal, colors.onBackground, colors.onSurfaceVariant, showAllPrices)
            }
        }
    }
}

@Composable
private fun StatusLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = studAppColors().onSurfaceVariant,
    )
}

@Composable
private fun MealRow(meal: Meal, primary: Color, secondary: Color, showAllPrices: Boolean = false) {
    val labels = mapOf(
        "students" to stringResource(R.string.home_mensa_price_students),
        "employees" to stringResource(R.string.home_mensa_price_employees),
        "pupils" to stringResource(R.string.home_mensa_price_pupils),
        "others" to stringResource(R.string.home_mensa_price_others),
    )
    val order = if (showAllPrices) {
        listOf("students", "employees", "pupils", "others")
    } else {
        listOf("students", "employees")
    }
    val prices = priceLine(meal, order, labels)
    Column(Modifier.fillMaxWidth()) {
        Text(meal.name, style = MaterialTheme.typography.bodyMedium, color = primary)
        if (meal.category.isNotBlank() || meal.notes.any { it.isNotBlank() }) {
            Spacer(Modifier.height(Spacing.xs))
            MealTags(category = meal.category, notes = meal.notes)
        }
        prices?.let {
            Spacer(Modifier.height(Spacing.xs))
            Text(it, style = MaterialTheme.typography.bodySmall, color = secondary)
        }
    }
}

/** Category + up to three diet/allergen notes as pill chips. The category is
 *  emphasised with the brand-soft fill; notes use the neutral surface fill so
 *  the dish keeps a clear visual hierarchy instead of a flat text run. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MealTags(category: String, notes: List<String>) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        if (category.isNotBlank()) MealTag(category, emphasized = true)
        notes.filter { it.isNotBlank() }.take(3).forEach { MealTag(it, emphasized = false) }
    }
}

@Composable
private fun MealTag(text: String, emphasized: Boolean) {
    val colors = studAppColors()
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = if (emphasized) colors.accentStrong else colors.onSurfaceVariant,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (emphasized) colors.accentSoft else colors.backgroundSecondary)
            .padding(horizontal = Spacing.s, vertical = Spacing.xxs),
    )
}

@Composable
private fun MensaLinkTile(url: String, onOpenUrl: (String) -> Unit, modifier: Modifier) {
    val colors = studAppColors()
    StudAppRimSurface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { onOpenUrl(url) },
    ) {
        Row(Modifier.padding(Spacing.m), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(36.dp).background(colors.accentSoft, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Restaurant,
                    contentDescription = null,
                    tint = colors.accentOnSoft,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.size(Spacing.m))
            Text(
                stringResource(R.string.home_mensa_open_web),
                style = MaterialTheme.typography.titleSmall,
                color = colors.onBackground,
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.8f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** Week view: canteen switcher + current/next week pager + Mon–Fri day strip + the day's menu with
 *  all supplied price tiers. Presented as a bottom sheet from the widget. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MensaWeekSheet(
    orgId: String,
    canteenIds: List<Int>,
    initialCanteenId: Int,
    mensa: MensaViewModel,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = studAppColors()
    var selectedCanteen by remember { mutableStateOf(initialCanteenId) }
    val names by mensa.names.collectAsStateWithLifecycle()
    val menus by mensa.dayMenus.collectAsStateWithLifecycle()
    val staleSince by mensa.staleSince.collectAsStateWithLifecycle()
    val week by mensa.week.collectAsStateWithLifecycle()

    LaunchedEffect(orgId, canteenIds) { mensa.loadNames(orgId, canteenIds) }
    LaunchedEffect(orgId, selectedCanteen, week.days) { mensa.loadMenus(orgId, listOf(selectedCanteen), week.days) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.l).padding(bottom = Spacing.xxl)) {
            Text(
                stringResource(R.string.home_mensa_week_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.onBackground,
            )
            Spacer(Modifier.height(Spacing.s))
            WeekPager(week = week, onShowWeek = mensa::showWeek)
            Spacer(Modifier.height(Spacing.s))

            if (canteenIds.size > 1) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                ) {
                    canteenIds.forEach { id ->
                        FilterChip(
                            selected = id == selectedCanteen,
                            onClick = { selectedCanteen = id },
                            label = { Text(names[id]?.takeIf { it.isNotBlank() } ?: "…") },
                        )
                    }
                }
                Spacer(Modifier.height(Spacing.m))
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                week.days.forEach { day ->
                    DayChip(
                        day = day,
                        selected = day == week.selectedDay,
                        onClick = { mensa.selectDay(day) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(Spacing.m))

            val key = MensaDayKey(selectedCanteen, week.selectedDay)
            MensaCard(menus[key] ?: MensaDayUi.Loading, showAllPrices = true)
            staleSince[key]?.let { MensaStaleHint(it, mensa.today()) }
            Spacer(Modifier.height(Spacing.s))
            MensaSourceNotice(onOpenUrl = onOpenUrl)
        }
    }
}

/** "This week" / "Next week" with arrows; the unavailable direction is disabled. */
@Composable
private fun WeekPager(week: MensaWeekUi, onShowWeek: (Boolean) -> Unit) {
    val colors = studAppColors()
    val format = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    val label = stringResource(if (week.isNextWeek) R.string.home_mensa_week_next else R.string.home_mensa_week_current)
    val description = stringResource(
        R.string.home_mensa_week_range_a11y,
        label,
        week.days.first().format(format),
        week.days.last().format(format),
    )
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onShowWeek(false) }, enabled = week.canShowPrevious) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = stringResource(R.string.home_mensa_week_previous_a11y),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = colors.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) {
                    contentDescription = description
                    liveRegion = LiveRegionMode.Polite
                },
        )
        IconButton(onClick = { onShowWeek(true) }, enabled = week.canShowNext) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.home_mensa_week_next_a11y),
            )
        }
    }
}

@Composable
private fun DayChip(day: LocalDate, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = studAppColors()
    val weekday = day.dayOfWeek.getDisplayName(TextStyle.SHORT, LocalConfiguration.current.locales[0])
    val weight = if (selected) FontWeight.Bold else FontWeight.Normal
    Column(
        modifier
            .clip(RoundedCornerShape(Radius.button))
            .background(if (selected) colors.accent else colors.backgroundSecondary)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .heightIn(min = HitTarget.minimum)
            .padding(vertical = Spacing.s),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            weekday,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = weight,
            color = if (selected) Color.White else colors.onSurfaceVariant,
        )
        Text(
            "${day.dayOfMonth}",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = weight,
            color = if (selected) Color.White else colors.onBackground,
        )
        // Shape cue in addition to the fill colour and the bold label, so the
        // selected day stays recognisable without relying on colour alone.
        Spacer(Modifier.height(3.dp))
        Box(
            Modifier
                .width(16.dp)
                .height(2.dp)
                .clip(CircleShape)
                .background(if (selected) Color.White else Color.Transparent),
        )
    }
}

/** Address of the OpenMensa project the source notice links to. */
internal const val OPENMENSA_URL = "https://openmensa.org"

/**
 * "Speiseplan: OpenMensa" – names where the plan comes from and
 * opens the project page through the external-link path: sanitizer first, then
 * the external browser. TalkBack reads the text, then the action.
 */
@Composable
private fun MensaSourceNotice(onOpenUrl: (String) -> Unit) {
    val colors = studAppColors()
    Row(
        Modifier
            .padding(top = Spacing.xs)
            .clip(RoundedCornerShape(Radius.button))
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.home_mensa_source_action),
            ) { if (ExternalLinkSanitizer.isSafe(OPENMENSA_URL)) onOpenUrl(OPENMENSA_URL) }
            .heightIn(min = HitTarget.minimum)
            .padding(horizontal = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.home_mensa_source),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
        )
        Spacer(Modifier.width(Spacing.xs))
        Icon(
            Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(12.dp),
        )
    }
}

/** "Stand: 11:30" under a plan shown from an older copy because the refresh failed. */
@Composable
private fun MensaStaleHint(fetchedAtMillis: Long, today: LocalDate) {
    val fetched = Instant.ofEpochMilli(fetchedAtMillis).atZone(ZoneId.systemDefault())
    val isToday = fetched.toLocalDate() == today
    val format = rememberDateFormat(
        if (isToday) LocalizedDateFormat.Style.TIME else LocalizedDateFormat.Style.SHORT_DATE_TIME,
    )
    Spacer(Modifier.height(Spacing.s))
    StatusLine(stringResource(R.string.home_mensa_stale, format.formatEpochMillis(fetchedAtMillis)))
}

// MARK: - helpers

private fun priceLine(meal: Meal, order: List<String>, labels: Map<String, String>): String? {
    val parts = order.mapNotNull { key ->
        meal.prices[key]?.let { "${labels[key] ?: key} ${euro(it)}" }
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

private val euroFormat by lazy {
    NumberFormat.getCurrencyInstance().apply {
        currency = Currency.getInstance("EUR")
    }
}

private fun euro(value: Double): String = euroFormat.format(value)
