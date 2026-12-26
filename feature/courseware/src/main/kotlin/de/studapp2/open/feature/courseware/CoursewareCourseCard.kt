// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.domain.courseware.CoursewareRepository
import de.studapp2.open.core.domain.courseware.valueOrNull
import de.studapp2.open.ui.components.StudAppIconTileSource
import de.studapp2.open.ui.components.StudAppSymbol
import de.studapp2.open.ui.components.StudAppTargetTile
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import de.studapp2.open.ui.R as UiR

/** Id of the Courseware card among the course page's cards. */
const val COURSEWARE_CARD_ID = "courseware"

/** Whether the course page shows the Courseware card. */
sealed interface CoursewareCardState {
    /** Not decided yet: the course page shows nothing in its place. */
    data object Unknown : CoursewareCardState

    data object Hidden : CoursewareCardState

    /**
     * [singleUnitId]: the course's only unit, opened directly by the card;
     * [singleTitle] its title, shown under the card title in place of the count.
     */
    data class Visible(
        val unitCount: Int,
        val singleUnitId: String?,
        val singleTitle: String? = null,
    ) : CoursewareCardState
}

/**
 * Decides the Courseware card of a course page with one request when the
 * page opens: the registry must report `courseware`, the instance must list
 * the required routes and the course must have a unit whose root page may be
 * opened. Any error hides the card; the general tools card stays as it is.
 * The unit list is kept in memory for 15 minutes (shared with the screen).
 */
class CoursewareCardViewModel(
    private val repository: CoursewareRepository,
    private val courseId: String,
    private val enabled: Boolean,
) : ViewModel() {
    private val _state = MutableStateFlow<CoursewareCardState>(
        if (enabled) CoursewareCardState.Unknown else CoursewareCardState.Hidden,
    )

    /** What the card shows. */
    val state: StateFlow<CoursewareCardState> = _state.asStateFlow()

    private var decision: Job? = null

    /** The course page has opened: decides again, while the last decision keeps showing. */
    fun refresh() {
        if (!enabled) return
        decision?.cancel()
        decision = viewModelScope.launch { _state.value = decide() }
    }

    private suspend fun decide(): CoursewareCardState {
        if (!repository.routesPresent()) return CoursewareCardState.Hidden
        val units = repository.units(courseId).valueOrNull.orEmpty()
        if (units.none { it.rootCanVisit }) return CoursewareCardState.Hidden
        return CoursewareCardState.Visible(units.size, units.singleOrNull()?.id, units.singleOrNull()?.title)
    }
}

/**
 * The Courseware card of a course page; nothing while undecided or hidden,
 * so no placeholder appears and vanishes again.
 *
 * @param onOpen Opens Courseware; with the unit id when the course has only one.
 */
@Composable
fun CoursewareCourseCard(viewModel: CoursewareCardViewModel, onOpen: (singleUnitId: String?) -> Unit) {
    LaunchedEffect(viewModel) { viewModel.refresh() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val visible = state as? CoursewareCardState.Visible ?: return
    StudAppTargetTile(
        title = stringResource(R.string.courseware_title),
        symbol = StudAppIconTileSource.StudApp(StudAppSymbol.Courseware),
        detail = visible.singleTitle
            ?: pluralStringResource(R.plurals.courseware_card_units, visible.unitCount, visible.unitCount),
        modifier = Modifier
            .clickable(
                onClickLabel = stringResource(UiR.string.ui_a11y_open),
                role = Role.Button,
            ) { onOpen(visible.singleUnitId) }
            .testTag("course.detail.card.$COURSEWARE_CARD_ID"),
    )
}
