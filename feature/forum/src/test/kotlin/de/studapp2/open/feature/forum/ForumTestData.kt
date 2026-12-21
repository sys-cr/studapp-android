// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.forum

import de.studapp2.open.core.domain.forum.ForumDiscussion
import de.studapp2.open.core.domain.forum.ForumPosting

internal const val ORG = "studip.example.org"
internal const val COURSE = "c1"
internal const val THREAD = "d1"

internal fun discussion(id: String = THREAD, title: String = "Thema $id") = ForumDiscussion(
    id = id,
    orgId = ORG,
    courseId = COURSE,
    title = title,
    isSticky = false,
    isClosed = false,
    authorId = "u1",
    authorName = "Kim Beispiel",
    typeName = null,
    postingsCount = 1,
    unreadCount = 0,
    recentActivity = 10,
    mkdate = 1,
    chdate = 10,
)

internal fun posting(id: String, authorId: String? = "u1", authorName: String? = "Kim Beispiel") = ForumPosting(
    id = id,
    orgId = ORG,
    discussionId = THREAD,
    parentId = null,
    bodyHtml = "<p>Text $id</p>",
    bodyPlain = "Text $id",
    isAnonymous = false,
    authorId = authorId,
    authorName = authorName,
    reactions = emptyList(),
    mkdate = 1,
    chdate = 1,
)
