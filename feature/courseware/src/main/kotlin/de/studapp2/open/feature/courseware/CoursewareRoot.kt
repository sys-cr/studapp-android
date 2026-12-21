// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.ui.components.bottomBarInset

/**
 * Courseware of one course: the unit list and the pages, with system back
 * walking back through them before leaving.
 */
@Composable
fun CoursewareRoot(
    viewModel: CoursewareViewModel,
    actions: CoursewareActions,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val back: () -> Unit = { if (!viewModel.back()) onClose() }
    BackHandler(onBack = back)
    val openFile = rememberCoursewareFileOpener(viewModel, snackbar) { viewModel.webPath()?.let(actions.openWeb) }
    Box(modifier.fillMaxSize()) {
        when (val destination = state.destination) {
            CoursewareDestination.Units -> CoursewareUnitsScreen(
                state = state.units,
                onBack = back,
                onOpenUnit = viewModel::openUnit,
                onRetry = viewModel::refreshUnits,
            )
            is CoursewareDestination.Page -> CoursewarePageScreen(
                state = state,
                elementId = destination.elementId,
                handlers = PageHandlers(
                    onBack = back,
                    onGoTo = viewModel::goTo,
                    onOpenPage = viewModel::openPage,
                    onRetry = viewModel::retry,
                    onOpenWeb = { elementId -> viewModel.webPath(elementId)?.let(actions.openWeb) },
                    onOpenUnitInWeb = { state.unit?.let(viewModel::webPath)?.let(actions.openWeb) },
                    blocks = BlockHandlers(
                        instanceHosts = actions.instanceHosts,
                        images = viewModel.images,
                        openExternal = actions.openExternal,
                        openBlubber = actions.openBlubber,
                        openWeb = { viewModel.webPath()?.let(actions.openWeb) },
                        openPage = viewModel::openPage,
                        openFile = openFile,
                    ),
                ),
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = bottomBarInset()))
    }
}
