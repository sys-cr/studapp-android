// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.entity

import androidx.room.Entity

/**
 * A fetched canteen day. Key `(orgId, canteenId, date)`; [date] is ISO
 * `YYYY-MM-DD`, so text order is date order. [mealsJson] holds the meals of
 * an open day (an empty array otherwise). Public data, but it names the site,
 * so it lives in the account database and goes with the sign-out wipe.
 */
@Entity(tableName = "mensa_days", primaryKeys = ["orgId", "canteenId", "date"])
data class MensaDayEntity(
    val orgId: String,
    val canteenId: Int,
    val date: String,
    val closed: Boolean,
    val mealsJson: String,
    val fetchedAt: Long,
)

/** A fetched canteen name. Key `(orgId, canteenId)`. */
@Entity(tableName = "mensa_canteens", primaryKeys = ["orgId", "canteenId"])
data class MensaCanteenEntity(
    val orgId: String,
    val canteenId: Int,
    val name: String,
    val fetchedAt: Long,
)
