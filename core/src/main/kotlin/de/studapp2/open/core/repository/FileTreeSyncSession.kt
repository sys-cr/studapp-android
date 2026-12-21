// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.repository

/**
 * Remembers which course file trees have already been crawled in this app
 * session.
 *
 * Filling a course's file preview costs one request per root folder plus one
 * per folder for its files – for a normal semester that is ~90 requests. The
 * Files root asks for every listed course, so without this every visit to the
 * tab re-crawled the whole semester. Shared (not per view model) so a crawl
 * triggered from one surface counts for the others too.
 *
 * A key is claimed **before** the crawl, so two concurrent callers cannot both
 * run it, and released again when the crawl fails so a retry is still possible.
 */
class FileTreeSyncSession {

    private val synced = HashSet<String>()

    /** Key for one course's tree. */
    fun key(orgId: String, courseId: String) = "$orgId::$courseId"

    /**
     * Claims [key] for a crawl. Returns false when this session already covered
     * it – the caller then skips. [force] (pull-to-refresh) re-claims it.
     */
    fun claim(key: String, force: Boolean): Boolean = synchronized(synced) {
        if (force) synced.remove(key)
        synced.add(key)
    }

    /** Releases a claim after a failed crawl so the next attempt runs again. */
    fun release(key: String) {
        synchronized(synced) { synced.remove(key) }
    }

    /** Drops every claim. Call on logout / account switch. */
    fun clear() {
        synchronized(synced) { synced.clear() }
    }
}
