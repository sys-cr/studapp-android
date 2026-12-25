// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.app.Application
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import de.studapp2.open.core.domain.mensa.Meal
import de.studapp2.open.ui.theme.StudAppTheme
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

/**
 * The tile names OpenMensa as the source, links it through the
 * external-link path and marks a plan shown from an older copy.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "en")
class MensaTileTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 9, 30)
    private val curry = Meal(1, "Chickpea curry", "VEGGIE & VEGAN", listOf("vegan"), mapOf("students" to 2.1))

    private fun show(staleSince: Map<MensaDayKey, Long> = emptyMap(), opened: MutableList<String> = mutableListOf()) {
        compose.setContent {
            StudAppTheme {
                MensaTile(
                    data = MensaTileData(
                        canteenIds = listOf(7),
                        names = mapOf(7 to "Hauptmensa"),
                        menus = mapOf(MensaDayKey(7, today) to MensaDayUi.Menu(listOf(curry))),
                        staleSince = staleSince,
                        today = today,
                    ),
                    pagerState = rememberPagerState(pageCount = { 1 }),
                    isFavorite = false,
                    actions = MensaTileActions(onToggleFavorite = {}, onShowWeek = {}, onOpenUrl = { opened += it }),
                )
            }
        }
    }

    @Test
    fun `the source notice is shown and opens openmensa org`() {
        val opened = mutableListOf<String>()
        show(opened = opened)

        compose.onNodeWithText("Chickpea curry").assertIsDisplayed()
        compose.onNodeWithText("Menu data: OpenMensa")
            .assertIsDisplayed()
            // TalkBack announces where the tap leads.
            .assert(
                SemanticsMatcher("click label") {
                    val label = it.config.getOrElseNullable(SemanticsActions.OnClick) { null }?.label
                    label == "Open openmensa.org in the browser"
                },
            )
            .performClick()

        assertEquals(listOf("https://openmensa.org"), opened)
    }

    @Test
    fun `a plan from an older copy shows when it was fetched`() {
        val fetchedAt = today.atTime(9, 30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        show(staleSince = mapOf(MensaDayKey(7, today) to fetchedAt))

        compose.onNodeWithText("As of 9:30", substring = true).assertIsDisplayed()
    }

    @Test
    fun `the carousel opens on the favourite however late it is read, and only once`() {
        val favorite = MutableSharedFlow<Int?>(replay = 1)
        lateinit var pager: PagerState
        compose.setContent {
            StudAppTheme {
                pager = rememberPagerState(pageCount = { 3 })
                HorizontalPager(pager) { Text("page $it") }
                OpenOnFavorite(favorite, listOf(7, 8, 9), pager)
            }
        }
        compose.runOnIdle { assertEquals(0, pager.currentPage) }

        favorite.tryEmit(9)
        compose.runOnIdle { assertEquals(2, pager.currentPage) }

        // A favourite chosen later does not turn the page.
        favorite.tryEmit(8)
        compose.runOnIdle { assertEquals(2, pager.currentPage) }
    }
}
