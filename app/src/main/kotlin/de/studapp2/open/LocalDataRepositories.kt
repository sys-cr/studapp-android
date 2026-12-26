// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.core.repository.AnnouncementRepository
import de.studapp2.open.core.repository.BlubberCommentRepository
import de.studapp2.open.core.repository.BlubberDraftRepository
import de.studapp2.open.core.repository.BlubberOutboxRepository
import de.studapp2.open.core.repository.BlubberThreadRepository
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.repository.EventRepository
import de.studapp2.open.core.repository.FileRepository
import de.studapp2.open.core.repository.ForumDiscussionRepository
import de.studapp2.open.core.repository.ForumPostingRepository
import de.studapp2.open.core.repository.HiddenAuthorRepository
import de.studapp2.open.core.repository.MessageRepository
import de.studapp2.open.core.repository.ScheduleRepository
import de.studapp2.open.core.repository.SessionStateRepository
import de.studapp2.open.core.repository.UserRepository

/**
 * Aggregates the per-org content repositories that the privacy data-export reads
 * from, so callers pass one cohesive dependency instead of a long parameter list.
 */
data class LocalDataRepositories(
    val courseRepository: CourseRepository,
    val announcementRepository: AnnouncementRepository,
    val eventRepository: EventRepository,
    val messageRepository: MessageRepository,
    val userRepository: UserRepository,
    val fileRepository: FileRepository,
    val blubberThreadRepository: BlubberThreadRepository,
    val blubberCommentRepository: BlubberCommentRepository,
    val blubberOutboxRepository: BlubberOutboxRepository,
    val blubberDraftRepository: BlubberDraftRepository,
    val forumDiscussionRepository: ForumDiscussionRepository,
    val forumPostingRepository: ForumPostingRepository,
    val scheduleRepository: ScheduleRepository,
    val hiddenAuthorRepository: HiddenAuthorRepository,
    val sessionRepository: SessionStateRepository,
)
