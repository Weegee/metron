// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import de.wg.metron.core.analysis.AppReport
import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.LevelPoint
import de.wg.metron.core.analysis.Range
import de.wg.metron.core.analysis.Report
import de.wg.metron.core.analysis.SystemPart
import de.wg.metron.core.analysis.SystemReport
import de.wg.metron.data.AccessState
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Invented data for the render and Compose tests, after the mock-ups of structure C: unplugged yesterday at 22:40,
 * now 17:10, 31 %. No values from a real device.
 */
object UiFixtures {
    val zone: ZoneId = ZoneId.of("Europe/Berlin")
    val since: Long = ZonedDateTime.of(2026, 12, 20, 22, 40, 0, 0, zone).toInstant().toEpochMilli()
    val now: Long = since + 1110 * MIN
    private const val MIN = 60_000L

    private val screenBands = listOf(0 to 30, 470 to 490, 560 to 585, 720 to 750, 930 to 950)

    private fun levelAt(m: Int): Double {
        var v = 100.0
        for (t in 0 until m) v -= if (screenBands.any { (a, b) -> t in a until b }) 0.1717 else 0.04833
        return v
    }

    val accessBasic = AccessState(false, false, false, false, false, false, false)
    val accessUsage = AccessState(true, false, false, false, false, false, false)
    val accessUsageShizuku = AccessState(true, false, false, false, true, true, false)
    val accessDeep = AccessState(true, true, true, true, false, false, false)

    private val steps = (0..1110 step 30).toList() + 1110

    private fun timeline(deep: Boolean): TimelineUi {
        val stepPairs = steps.distinct().zipWithNext()
        fun lane(kind: LaneKind, share: (Int, Int) -> Float) = Lane(kind, stepPairs.mapNotNull { (a, b) ->
            val s = share(a, b)
            if (s > 0f) LaneSegment(since + a * MIN, since + b * MIN, s) else null
        })
        val screen = lane(LaneKind.SCREEN) { a, b ->
            screenBands.sumOf { (x, y) -> (minOf(b, y) - maxOf(a, x)).coerceAtLeast(0) }.toFloat() / (b - a)
        }
        val lanes = if (deep) {
            listOf(
                screen,
                lane(LaneKind.CELL) { a, _ -> if (a % 90 < 60) 0.7f else 0.2f },
                lane(LaneKind.CPU) { a, _ -> if (a >= 477) 0.45f else 0.05f },
                lane(LaneKind.GPS) { a, _ -> if (a in 720..749) 0.8f else 0f },
            )
        } else {
            listOf(screen)
        }
        return TimelineUi(
            startMs = since, endMs = now,
            points = steps.distinct().map { LevelPoint(since + it * MIN, levelAt(it).toInt(), false, false) },
            lanes = lanes, stepsMs = steps.distinct().map { since + it * MIN },
        )
    }

    private fun app(key: String, share: Double?, screen: Long, background: Long?, fgs: Long = 0, mobileBg: Long = 0) = AppReport(
        key = key, packages = listOf(key), sharePercent = share, powerMah = share?.let { it * 30 },
        onScreenMs = screen, backgroundMs = background, foregroundServiceMs = fgs, cpuMs = background?.let { it / 8 },
        partialWakelockMs = null, longestWakelockMs = null, wakeupAlarms = null, jobCount = null, gpsMs = null,
        wifiScansBackground = null, mobileBytes = mobileBg, wifiBytes = 0, mobileBackgroundBytes = mobileBg,
    )

    private val deepApps = listOf(
        app("org.example.pods", 24.0, 0, 1110 * MIN),
        app("org.example.music", 11.0, 12 * MIN, 100 * MIN, fgs = 100 * MIN, mobileBg = 283_000_000),
        app("org.example.browser", 8.0, 48 * MIN, 5 * MIN),
        app("org.example.chat", 4.0, 9 * MIN, 20 * MIN),
        app("org.example.push", 3.0, 0, 40 * MIN),
        app("org.example.maps", 3.0, 22 * MIN, 2 * MIN),
        app("org.example.store", 1.0, 0, 3 * MIN),
    )

    val names = mapOf(
        "org.example.pods" to "LibrePods", "org.example.music" to "Tidal", "org.example.browser" to "Vanadium",
        "org.example.chat" to "Signal", "org.example.push" to "ntfy", "org.example.maps" to "Organic Maps",
        "org.example.store" to "Obtainium", "system" to "Mobile network",
    )

    private val system = listOf(
        SystemReport(SystemPart.SCREEN, 21.0, 630.0, 125 * MIN),
        SystemReport(SystemPart.CELL, 9.0, 270.0, 610 * MIN),
        SystemReport(SystemPart.ANDROID_SYSTEM, 7.0, 210.0, null),
        SystemReport(SystemPart.IDLE, 5.0, 150.0, 985 * MIN),
        SystemReport(SystemPart.WIFI, 2.0, 60.0, 120 * MIN),
    )

    private fun report(level: Level, apps: List<AppReport>, sys: List<SystemReport>) = Report(
        Range.SINCE_CHARGE, since, now, level, emptyList(), 3.8, 2.9, 1110 * MIN, 125 * MIN, 985 * MIN,
        apps, sys, emptyList(), emptySet(),
    )

    private fun rows(apps: List<AppReport>) = apps.map { AppRow(it, names[it.key] ?: it.key) }

    val firstStart = StartUiState(loading = false, nowMs = now, access = accessBasic)

    val basic = StartUiState(
        loading = false, nowMs = now, access = accessBasic, level = Level.BASIC, levelPercent = 31, sinceMs = since,
        drainPerHour = 3.8, drainScreenOffPerHour = null, timeline = timeline(false).copy(lanes = emptyList()),
        report = report(Level.BASIC, emptyList(), emptyList()),
    )

    private val usageApps = listOf(
        app("org.example.browser", null, 48 * MIN, null),
        app("org.example.music", null, 12 * MIN, null, fgs = 100 * MIN, mobileBg = 283_000_000),
        app("org.example.chat", null, 9 * MIN, null),
        app("org.example.pods", null, 0, null),
    )

    val usage = basic.copy(
        access = accessUsage, level = Level.USAGE, timeline = timeline(false),
        findings = listOf(FindingUi(FindingKind.BACKGROUND_DATA, "org.example.music", "Tidal", 283_000_000.0, since)),
        apps = rows(usageApps), report = report(Level.USAGE, usageApps, emptyList()),
    )

    val deep = basic.copy(
        access = accessDeep, level = Level.DEEP, drainScreenOffPerHour = 2.9, timeline = timeline(true),
        findings = listOf(
            FindingUi(FindingKind.BACKGROUND_CPU, "org.example.pods", "LibrePods", 142.0 * MIN, since + 477 * MIN),
            FindingUi(FindingKind.MODEM_ACTIVE, "system", "Mobile network", 0.74, since),
        ),
        apps = rows(deepApps), system = system, report = report(Level.DEEP, deepApps, system),
    )

    val deepSelected = deep.copy(selection = (since + 480 * MIN) to (since + 630 * MIN))

    val deepSystem = deep.copy(tab = ListTab.SYSTEM)

    val usageSystem = usage.copy(tab = ListTab.SYSTEM)

    val charging = deep.copy(plugged = true, levelPercent = 64, findings = emptyList())

    val dumpError = deep.copy(checkinFailure = "TIMEOUT", findings = emptyList())
}
