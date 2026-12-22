// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import android.text.format.DateFormat
import de.wg.metron.R
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Numbers, durations and times in the language of the app ("2 h 22 min", "3,8 %", "gestern 22:40"). */
class Format(private val context: Context, private val zone: ZoneId = ZoneId.systemDefault()) {
    val locale: Locale get() = context.resources.configuration.locales[0]

    fun number(value: Double, decimals: Int): String =
        NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = decimals
            maximumFractionDigits = decimals
        }.format(value)

    /** Percent with one decimal below 10, else whole. */
    fun percent(value: Double): String =
        context.getString(R.string.format_percent, number(value, if (value < 10) 1 else 0))

    fun wholePercent(value: Int): String = context.getString(R.string.format_percent, number(value.toDouble(), 0))

    fun duration(ms: Long): String {
        val minutes = ms / 60_000
        return when {
            minutes >= 60 -> context.getString(R.string.format_hours_minutes, minutes / 60, minutes % 60)
            ms in 1_000 until 60_000 -> context.getString(R.string.format_seconds, ms / 1000)
            else -> context.getString(R.string.format_minutes, minutes)
        }
    }

    fun megabytes(bytes: Long): String =
        context.getString(R.string.format_megabytes, number(bytes / 1_000_000.0, if (bytes < 10_000_000) 1 else 0))

    /** "17:10" today, "gestern 22:40" yesterday, else the date with the time. */
    fun time(ms: Long, nowMs: Long): String {
        val at = Instant.ofEpochMilli(ms).atZone(zone)
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val clock = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "Hm"), locale).format(at)
        return when (at.toLocalDate()) {
            today -> clock
            today.minusDays(1) -> context.getString(R.string.format_yesterday, clock)
            else -> DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMMHm"), locale).format(at)
        }
    }

    /** Only the clock time, for axis labels. */
    fun clock(ms: Long): String =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "Hm"), locale)
            .format(Instant.ofEpochMilli(ms).atZone(zone))

    fun day(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    val zoneId: ZoneId get() = zone
}
