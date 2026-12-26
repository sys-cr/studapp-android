// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.snapshots

import android.app.Application
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.Modifier
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import de.studapp2.open.MensaDayKey
import de.studapp2.open.MensaDayUi
import de.studapp2.open.MensaTile
import de.studapp2.open.MensaTileActions
import de.studapp2.open.MensaTileData
import de.studapp2.open.core.domain.mensa.Meal
import de.studapp2.open.ui.theme.Spacing
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneOffset

/** Reference renders of the mensa tile. Record with `recordRoborazziDebug`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = RobolectricDeviceQualifiers.Pixel5)
class MensaSnapshotTest {

    private val today = LocalDate.of(2026, 9, 30)

    private val meals = listOf(
        meal(1, "Kichererbsen-Curry mit Basmatireis", "VEGGIE & VEGAN", listOf("vegan"), 2.1 to 3.6),
        meal(2, "Hähnchenbrust mit Kartoffelgratin", "FLEISCH & MEER", emptyList(), 3.4 to 4.9),
    )

    private fun meal(id: Int, name: String, counter: String, notes: List<String>, prices: Pair<Double, Double>) =
        Meal(id, name, counter, notes, mapOf("students" to prices.first, "employees" to prices.second))

    /** Two canteens, today's plan from an older copy (offline), and the source notice. */
    @Test
    fun mensaTile() = snapshotMatrix("mensa_tile") {
        MensaTile(
            data = MensaTileData(
                canteenIds = listOf(7, 8),
                names = mapOf(7 to "Hauptmensa", 8 to "Nebenmensa"),
                menus = mapOf(MensaDayKey(7, today) to MensaDayUi.Menu(meals)),
                staleSince = mapOf(
                    MensaDayKey(7, today) to today.atTime(9, 30).toInstant(ZoneOffset.UTC).toEpochMilli(),
                ),
                today = today,
            ),
            pagerState = rememberPagerState(pageCount = { 2 }),
            isFavorite = true,
            actions = MensaTileActions(onToggleFavorite = {}, onShowWeek = {}, onOpenUrl = {}),
            modifier = Modifier.padding(Spacing.l),
        )
    }
}
