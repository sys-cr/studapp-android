// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * A node in the course catalogue / VV tree . [id] is the full `classname_id`.
 *
 * @property id Full `classname_id` of the node.
 * @property name Display name.
 * @property hasChildren Whether the node has child nodes to browse into.
 */
data class CatalogueNode(
    val id: String,
    val name: String,
    val hasChildren: Boolean,
    /** Institution-admin visibility flag. Hidden nodes are filtered out. */
    val visible: Boolean = true,
)
