// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.files

/**
 * Stable document identifiers for the Stud.IP Files-app integration.
 *
 * Each id encodes the node type plus the path context needed to resolve it
 * against the file repository without a parent lookup. Fields are joined by the
 * ASCII unit-separator (0x1F), which never occurs in Stud.IP ids, org slugs or
 * the literal type tags – so parsing is unambiguous.
 */
internal sealed interface DocId {
    fun encode(): String

    /** The single provider root (the courses container). */
    data object Root : DocId {
        override fun encode(): String = "root"
    }

    /** A course – its children are the course's root folders. */
    data class Course(val org: String, val courseId: String) : DocId {
        override fun encode(): String = join("course", org, courseId)
    }

    /** A folder – its children are subfolders and files. */
    data class FolderNode(val org: String, val courseId: String, val folderId: String) : DocId {
        override fun encode(): String = join("folder", org, courseId, folderId)
    }

    /** A downloadable file leaf. */
    data class FileNode(
        val org: String,
        val courseId: String,
        val folderId: String,
        val fileId: String,
    ) : DocId {
        override fun encode(): String = join("file", org, courseId, folderId, fileId)
    }

    companion object {
        private const val SEP = "\u001F"

        private fun join(vararg parts: String): String = parts.joinToString(SEP)

        /** Parses an encoded id; unknown or malformed ids collapse to [Root]. */
        fun parse(raw: String?): DocId {
            val p = raw?.split(SEP) ?: return Root
            return when (p.getOrNull(0)) {
                "course" -> if (p.size == 3) Course(p[1], p[2]) else Root
                "folder" -> if (p.size == 4) FolderNode(p[1], p[2], p[3]) else Root
                "file" -> if (p.size == 5) FileNode(p[1], p[2], p[3], p[4]) else Root
                else -> Root
            }
        }
    }
}
