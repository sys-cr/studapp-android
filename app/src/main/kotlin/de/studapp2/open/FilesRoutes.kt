// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.repository.PERSONAL_FILES_COURSE_ID
import de.studapp2.open.feature.files.FilesScreen
import de.studapp2.open.feature.files.FilesViewModel
import de.studapp2.open.feature.files.FolderScreen
import de.studapp2.open.feature.files.R
import de.studapp2.open.feature.files.RecentFilesScreen
import org.koin.androidx.compose.koinViewModel

@Composable
internal fun FilesRoute(
    session: SessionState,
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit = {},
) {
    val vm: FilesViewModel = koinViewModel {
        org.koin.core.parameter.parametersOf(session.orgId, session.jsonApiBaseUrl)
    }
    val stack = rememberSaveable(saver = FolderStackSaver) {
        mutableStateListOf<FolderNav>()
    }

    if (stack.isEmpty()) {
        val personalTitle = stringResource(R.string.files_my_files)
        FilesScreen(
            viewModel = vm,
            onCourseClick = { stack.add(FolderNav(it.id, null, it.displayTitle)) },
            onPersonalClick = {
                stack.add(FolderNav(PERSONAL_FILES_COURSE_ID, null, personalTitle))
            },
            onOpenSettings = onOpenSettings,
            modifier = modifier,
        )
    } else {
        val top = stack.last()
        BackHandler { stack.removeAt(stack.lastIndex) }
        FolderScreen(
            viewModel = vm,
            courseId = top.courseId,
            folderId = top.folderId,
            title = top.title,
            onFolderClick = { stack.add(FolderNav(top.courseId, it.id, it.name)) },
            onBack = { stack.removeAt(stack.lastIndex) },
            modifier = modifier,
        )
    }
}

@Composable
internal fun RecentFilesRoute(
    session: SessionState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm: FilesViewModel = koinViewModel {
        org.koin.core.parameter.parametersOf(session.orgId, session.jsonApiBaseUrl)
    }
    RecentFilesScreen(
        viewModel = vm,
        onBack = onBack,
        modifier = modifier,
    )
}

/** A single level in the Files folder-browser stack. */
internal data class FolderNav(val courseId: String, val folderId: String?, val title: String)

/**
 * Keeps the folder-browser stack across recreation. Each level is flattened to
 * three strings; an empty folder id means the course root.
 */
internal val FolderStackSaver: Saver<SnapshotStateList<FolderNav>, Any> =
    listSaver<SnapshotStateList<FolderNav>, String>(
        save = { stack -> stack.flatMap { listOf(it.courseId, it.folderId.orEmpty(), it.title) } },
        restore = { flat ->
            flat.chunked(3)
                .filter { it.size == 3 }
                .map { FolderNav(it[0], it[1].ifEmpty { null }, it[2]) }
                .toMutableStateList()
        },
    )
