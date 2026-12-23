// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

/**
 * What a row of `app_day` and of `day` takes besides the app's name, indices and page overhead included. Measured
 * with DayStorageTest on 2026-12-23: 60 days of 200 invented apps.
 */
private const val ROW_BYTES = 90L
private const val DAY_BYTES = 120L

/** Roughly what one day of daily values takes in the database; null before there is a day with apps. */
fun bytesPerDay(size: DaySize): Long? {
    if (size.days == 0 || size.appRows == 0) return null
    // The name of an app lies in the table and in the index.
    return (size.appRows * ROW_BYTES + 2 * size.keyChars) / size.days + DAY_BYTES
}
