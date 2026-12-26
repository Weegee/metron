// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import android.text.format.DateFormat
import androidx.annotation.StringRes
import de.wg.metron.R
import de.wg.metron.core.analysis.SystemGroup
import de.wg.metron.core.analysis.SystemPlace
import de.wg.metron.core.analysis.group
import de.wg.metron.core.analysis.placeOf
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

    /** A share with its charge, so that it compares with the values in mAh below it. */
    fun share(percent: Double, mah: Double?): String =
        if (mah == null) percent(percent) else context.getString(R.string.share_value, percent(percent), milliampHours(mah))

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
    /** Date and time, "Mon 21 Dec, 21:55": a period never leaves the day open. */
    fun dateTime(ms: Long): String =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEdMMMHm"), locale)
            .format(Instant.ofEpochMilli(ms).atZone(zone))

    fun clock(ms: Long): String =
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "Hm"), locale)
            .format(Instant.ofEpochMilli(ms).atZone(zone))

    fun day(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    val zoneId: ZoneId get() = zone

    /** The everyday name of a power component of `--usage`; an unknown one as Android writes it. */
    fun component(name: String): String {
        val id = when (name.lowercase()) {
            "screen", "display" -> R.string.component_screen
            "ambient_display" -> R.string.component_ambient_display
            "cpu" -> R.string.component_cpu
            "gpu" -> R.string.component_gpu
            "tpu" -> R.string.component_tpu
            "mobile_radio", "modem" -> R.string.component_mobile_radio
            "wifi" -> R.string.component_wifi
            "bluetooth" -> R.string.component_bluetooth
            "gnss" -> R.string.component_gnss
            "wakelock" -> R.string.component_wakelock
            "audio" -> R.string.component_audio
            "video" -> R.string.component_video
            "camera" -> R.string.component_camera
            "flashlight" -> R.string.component_flashlight
            "sensors" -> R.string.component_sensors
            "memory" -> R.string.component_memory
            "system_services" -> R.string.component_system_services
            "phone" -> R.string.component_phone
            "idle" -> R.string.component_idle
            else -> return name
        }
        return context.getString(id)
    }

    fun milliampHours(mah: Double): String = number(mah, if (mah < 10) 1 else 0)

    /**
     * The largest components with their share of the sum and their charge; those below one percent are left out.
     * [value] is the text for both, which also names what the share is of.
     */
    fun components(
        components: Map<String, Double>, colors: ChartColors, @StringRes value: Int, onOpen: ((SystemPlace) -> Unit)? = null,
    ): List<Fact> {
        val total = components.values.sum()
        return components.entries.sortedByDescending { it.value }.filter { total > 0 && it.value * 100 / total >= 1.0 }.take(5).map {
            Fact(component(it.key), context.getString(value, percent(it.value * 100 / total), milliampHours(it.value)),
                color = colors.ofComponent(it.key),
                // Only a piece of the phone has a page that says who else used it.
                open = placeOf(it.key).takeIf { place -> onOpen != null && place.group == SystemGroup.HARDWARE }
                    ?.let { place -> { onOpen?.invoke(place) } })
        }
    }

    /** The component that took the most, such as "Mobile radio", or null without components. */
    fun mainCause(components: Map<String, Double>): String? = components.entries.filter { it.value > 0 }.maxByOrNull { it.value }
        ?.let { component(it.key) }
}
