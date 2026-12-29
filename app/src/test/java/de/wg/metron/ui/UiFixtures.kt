// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import de.wg.metron.core.tips.PhoneState
import de.wg.metron.core.tips.Saving
import de.wg.metron.core.tips.Tip
import de.wg.metron.core.tips.TipKind
import de.wg.metron.core.tips.TipResult
import de.wg.metron.store.FollowedTip
import de.wg.metron.core.advice.SettingState
import de.wg.metron.core.advice.Setting
import de.wg.metron.core.advice.Span
import de.wg.metron.core.advice.Rule
import de.wg.metron.core.advice.Metric
import de.wg.metron.core.advice.FollowResult
import de.wg.metron.core.advice.Advice
import de.wg.metron.core.analysis.AppReport
import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.core.analysis.Level
import de.wg.metron.core.analysis.LevelPoint
import de.wg.metron.core.analysis.PowerSource
import de.wg.metron.core.analysis.Range
import de.wg.metron.core.analysis.Report
import de.wg.metron.core.analysis.SystemPart
import de.wg.metron.core.analysis.SystemPlace
import de.wg.metron.core.analysis.SystemReport
import de.wg.metron.core.analysis.systemRows
import de.wg.metron.core.analysis.WakeNames
import de.wg.metron.data.AccessState
import de.wg.metron.data.ServiceState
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
        // Not from full, so that the curve ends at the level the pages name.
        var v = 89.0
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
            points = steps.distinct().map {
                val charged = if (it >= 630) 12 else if (it == 600) 6 else 0
                LevelPoint(since + it * MIN, (levelAt(it).toInt() + charged).coerceAtMost(100), it in 570..630, false)
            },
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
        app("org.example.pods", 24.0, 0, 1030 * MIN).copy(components = mapOf("cpu" to 410.0, "bluetooth" to 220.0, "wakelock" to 90.0)),
        app("org.example.music", 13.0, 12 * MIN, 100 * MIN, fgs = 100 * MIN, mobileBg = 283_000_000)
            .copy(components = mapOf("mobile_radio" to 250.0, "audio" to 100.0, "cpu" to 40.0)),
        app("org.example.browser", 11.0, 48 * MIN, 5 * MIN),
        app("org.example.chat", 6.0, 9 * MIN, 20 * MIN),
        app("org.example.push", 4.0, 0, 40 * MIN),
        app("org.example.maps", 4.0, 22 * MIN, 2 * MIN),
        app("org.example.store", 1.0, 0, 3 * MIN),
        app("org.example.systemui", 7.0, 0, 30 * MIN).copy(components = mapOf("cpu" to 170.0, "wakelock" to 40.0)),
    )

    val names = mapOf(
        "org.example.pods" to "LibrePods", "org.example.music" to "Tidal", "org.example.browser" to "Vanadium",
        "org.example.chat" to "Signal", "org.example.push" to "ntfy", "org.example.maps" to "Organic Maps",
        "org.example.store" to "Obtainium (entfernt)", "org.example.systemui" to "System UI", "system" to "Mobile network",
    )

    private val system = listOf(
        SystemReport(SystemPart.SCREEN, 15.0, 450.0, 125 * MIN),
        SystemReport(SystemPart.CELL, 6.0, 180.0, 610 * MIN),
        SystemReport(SystemPart.ANDROID_SYSTEM, 4.0, 120.0, null, mapOf("cpu" to 70.0, "wakelock" to 30.0, "wifi" to 20.0)),
        SystemReport(SystemPart.IDLE, 1.0, 30.0, 925 * MIN),
        SystemReport(SystemPart.WIFI, 1.0, 30.0, 120 * MIN),
        SystemReport(SystemPart.UNATTRIBUTED, 3.0, 90.0, null),
    )

    private fun report(level: Level, apps: List<AppReport>, sys: List<SystemReport>) = Report(
        Range.SINCE_CHARGE, since, now, level, emptyList(), 3.8, 2.9, 1050 * MIN, 125 * MIN, 925 * MIN,
        apps, sys, emptyList(), emptySet(), PowerSource.USAGE.takeIf { level == Level.DEEP },
    )

    private fun rows(apps: List<AppReport>) = apps.map { AppRow(it, names[it.key] ?: it.key, it.key == "org.example.systemui") }

    private val usageApps = listOf(
        app("org.example.browser", null, 48 * MIN, null),
        app("org.example.music", null, 12 * MIN, null, fgs = 100 * MIN, mobileBg = 283_000_000),
        app("org.example.chat", null, 9 * MIN, null),
        app("org.example.pods", null, 0, null),
    )

    private fun appTimeline(): TimelineUi {
        val base = timeline(true)
        val share = steps.distinct().map { LevelPoint(since + it * MIN, (24.0 * it / 1110 + 0.6 * kotlin.math.sin(it / 80.0)).toInt().coerceAtLeast(0), false, false) }
        fun lane(kind: LaneKind, pick: (Int) -> Float) = Lane(kind, steps.distinct().zipWithNext().mapNotNull { (a, b) ->
            pick(a).takeIf { it > 0f }?.let { LaneSegment(since + a * MIN, since + b * MIN, it) }
        })
        return base.copy(points = share, share = true, yMax = 30, lanes = listOf(
            lane(LaneKind.CPU) { if (it >= 477) 0.45f else 0f },
            lane(LaneKind.WAKELOCK) { if (it in 477..576 || it in 700..789) 1f else 0f },
            lane(LaneKind.NETWORK) { 0f },
            lane(LaneKind.ALARMS) { if (it in listOf(480, 540, 600, 780, 990)) 0.6f else 0f },
        ))
    }

    val appDeep = AppDetailUi(
        key = "org.example.pods", name = "LibrePods", nowMs = now, level = Level.DEEP,
        powerSource = PowerSource.USAGE,
        app = deepApps.first().copy(cpuMs = 142 * MIN, partialWakelockMs = 190 * MIN, longestWakelockMs = 100 * MIN, wakeupAlarms = 5, jobCount = 2, gpsMs = 0),
        findings = listOf(FindingUi(FindingKind.BACKGROUND_CPU, "org.example.pods", "LibrePods", 142.0 * MIN, since + 477 * MIN)),
        timeline = appTimeline(), wakelockCount = 2,
    )

    /** [appDeep] with a recommendation of every span. */
    val appAdvised by lazy {
        appDeep.copy(
            advice = AppAdviceUi(
                rows = listOf(
                    advice(Span.TODAY, Rule.FINDING, "org.example.pods", Metric.CPU, 142.0 * MIN, 21.0 * MIN, "LibrePods", appDeep.findings[0]),
                    advice(Span.WEEK, Rule.MORE_DATA, "org.example.pods", Metric.BACKGROUND_DATA, 420_000_000.0, 60_000_000.0, "LibrePods"),
                    advice(Span.LONG, Rule.ALWAYS_BACKGROUND, "org.example.pods", Metric.POWER_SHARE, 0.09, 0.01, "LibrePods"),
                ),
                missingDays = 0,
            ),
        )
    }

    /** Nothing to recommend and nothing found. */
    val appNothing get() = appDeep.copy(findings = emptyList(), advice = AppAdviceUi(missingDays = 0))

    val appProtected get() = appDeep.copy(isProtected = true, advice = AppAdviceUi(missingDays = 0))

    /** One action is being measured again, set by Metron, another one was done by hand and helped. */
    val appMeasuring get() = appNothing.copy(
        advice = AppAdviceUi(
            changes = listOf(
                changed(11, Setting.BACKGROUND_USE, "pods", "LibrePods", now - 60 * MIN, true, Metric.POWER,
                    FollowResult.Measuring(5.0, 3, 7)),
            ),
            followed = listOf(
                followed(1, "org.example.pods", "LibrePods", Metric.BACKGROUND_DATA, FollowResult.Less(9_000_000.0, 3_000_000.0, 9)),
            ),
            missingDays = 0,
        ),
    )

    val appUsage = AppDetailUi(
        key = "org.example.music", name = "Tidal", nowMs = now, level = Level.USAGE, app = usageApps[1],
        findings = listOf(FindingUi(FindingKind.BACKGROUND_DATA, "org.example.music", "Tidal", 283_000_000.0, since)),
        timeline = timeline(false), wakelockCount = null, service = ServiceState.Ended(since + 613 * MIN, 100 * MIN), restricted = true,
        advice = AppAdviceUi(missingDays = 0),
    )

    val systemDeep = SystemDetailUi(
        powerSource = PowerSource.USAGE,
        part = SystemPart.CELL, level = Level.DEEP, parts = system, radioActiveMs = 610 * MIN, unpluggedMs = 1050 * MIN,
        kernelWakelocks = WakeNames.wakelocks(mapOf("PowerManagerService.Display" to 125 * MIN, "NETLINK" to 41 * MIN,
            "wlan_rx_wake" to 17 * MIN, "wlan_wake" to 5 * MIN)),
        wakeupReasons = WakeNames.reasons(mapOf("Abort: Pending Wakeup Sources: wlan_rx_wake" to 212L, "unknown" to 88L, "rtc0" to 40L)),
    )

    val systemAndroid = systemDeep.copy(part = SystemPart.ANDROID_SYSTEM)

    /** Parts Android has no row of its own for: calls and the processor, one too small to list, and one nobody knows. */
    private val systemWithOthers = system.map {
        if (it.part == SystemPart.SCREEN) it.copy(sharePercent = 5.0, powerMah = 150.0, components = mapOf("screen" to 120.0, "ambient_display" to 30.0))
        else it
    } + SystemReport(SystemPart.OTHER, 10.0, 300.0, null, mapOf("phone" to 210.0, "cpu" to 59.0, "camera" to 1.0, "vendor_rail" to 30.0))

    val deepOthers get() = deep.copy(system = systemWithOthers, report = deep.report!!.copy(system = systemWithOthers))

    private fun page(part: SystemPart, component: String? = null) = SystemPlace(part, component).let {
        systemDeep.copy(part = part, component = component, parts = systemRows(systemWithOthers),
            users = partUsers(it, deepOthers.apps, systemWithOthers))
    }

    val systemCell get() = page(SystemPart.CELL)
    val systemScreen get() = page(SystemPart.SCREEN)
    val systemIdle get() = page(SystemPart.IDLE)
    val systemCalls get() = page(SystemPart.OTHER, "phone")
    /** All of it is billed to apps, so that it has no share of its own. */
    val systemAudio get() = page(SystemPart.OTHER, "audio")

    val systemUsage = systemDeep.copy(level = Level.USAGE, parts = emptyList(), kernelWakelocks = emptyList(), wakeupReasons = emptyList())

    val firstStart = StartUiState(loading = false, nowMs = now, access = accessBasic)

    val basic = StartUiState(
        loading = false, nowMs = now, updatedMs = now - 2 * MIN, access = accessBasic, level = Level.BASIC, levelPercent = 31, sinceMs = since,
        drainPerHour = 3.8, drainScreenOffPerHour = null, timeline = timeline(false).copy(lanes = emptyList()),
        report = report(Level.BASIC, emptyList(), emptyList()),
    )

    val usage = basic.copy(
        access = accessUsage, level = Level.USAGE, timeline = timeline(false),
        findings = listOf(FindingUi(FindingKind.BACKGROUND_DATA, "org.example.music", "Tidal", 283_000_000.0, since)),
        apps = rows(usageApps), report = report(Level.USAGE, usageApps, emptyList()),
    )

    val deep = basic.copy(
        days = DaysUi(730, 37_000, java.time.LocalDate.of(2026, 9, 1)),
        access = accessDeep, level = Level.DEEP, drainScreenOffPerHour = 2.9, timeline = timeline(true),
        findings = listOf(
            FindingUi(FindingKind.BACKGROUND_CPU, "org.example.pods", "LibrePods", 142.0 * MIN, since + 477 * MIN, strong = true),
            FindingUi(FindingKind.MODEM_ACTIVE, "system", "Mobile network", 0.74, since),
        ),
        apps = rows(deepApps), system = system, report = report(Level.DEEP, deepApps, system),
        health = HealthUi(
            cycleCount = 582, temperatureDeciC = 301, capacityMah = 4360, healthPercent = 87, designMah = 5022,
            capacitySource = CapacitySource.RUNS, runs = 5, suppliedMah = 5022,
        ),
    )

    private val sectionApps = listOf(
        deepApps[0].copy(sharePercent = 36.0, backgroundMs = 150 * MIN),
        app("org.example.browser", 14.0, 18 * MIN, 2 * MIN),
        app("org.example.music", 6.0, 4 * MIN, 25 * MIN).copy(components = deepApps[1].components),
        app("org.example.chat", 4.0, 5 * MIN, 6 * MIN),
        app("org.example.maps", 2.0, 3 * MIN, 1 * MIN),
        app("org.example.systemui", 8.0, 0, 6 * MIN),
    )

    private val sectionSystem = listOf(
        SystemReport(SystemPart.SCREEN, 17.0, 45.0, 30 * MIN),
        SystemReport(SystemPart.CELL, 6.0, 16.0, 80 * MIN),
        SystemReport(SystemPart.ANDROID_SYSTEM, 4.0, 11.0, null),
        SystemReport(SystemPart.UNATTRIBUTED, 3.0, 8.0, null),
    )

    val deepSelected = deep.copy(
        selection = (since + 480 * MIN) to (since + 630 * MIN),
        sectionApps = rows(sectionApps),
        sectionReport = report(Level.DEEP, sectionApps, sectionSystem).copy(
            fromMs = since + 480 * MIN, toMs = since + 630 * MIN, drainPercentPerHour = 5.4, drainScreenOffPercentPerHour = 4.1,
        ),
    )

    private fun advice(
        span: Span, rule: Rule, subject: String, metric: Metric, value: Double, normal: Double?, name: String,
        finding: FindingUi? = null, cause: Metric = metric, causeValue: Double? = null, causeNormal: Double? = null,
        cellShare: Double? = null, cellShareOther: Double? = null, workdays: Boolean? = null,
    ) = AdviceUi(
        Advice(
            span, rule, subject, metric, value, normal, value, normal, cause, causeValue, causeNormal,
            cellShare = cellShare, cellShareOther = cellShareOther, workdays = workdays,
            finding = finding?.kind, basis = if (normal == null) 0 else 8,
        ),
        name, subject.takeIf { it != "system" }, finding?.strong == true, finding,
    )

    private fun followed(id: Long, subject: String, name: String, metric: Metric, result: FollowResult) = FollowedUi(
        id, metric, Rule.MORE_DATA, null, subject, name, subject, java.time.LocalDate.of(2026, 12, 12), result,
    )

    /** A recommendation to restrict an app: its sheet opens the battery page. */
    val restrict = advice(Span.TODAY, Rule.FINDING, "org.example.pods", Metric.JOBS, 420.0, 40.0, "LibrePods")

    /** One recommendation per span, one action that helped and one still being measured. */
    val advice = deep.copy(
        advice = listOf(
            advice(Span.TODAY, Rule.FINDING, "org.example.pods", Metric.CPU, 142.0 * MIN, 21.0 * MIN, "LibrePods", deep.findings[0]),
            advice(Span.TODAY, Rule.FINDING, "system", Metric.RADIO, 0.74, 0.31, "Mobile network", deep.findings[1]),
            advice(Span.WEEK, Rule.MORE_POWER, "org.example.browser", Metric.POWER, 820.0, 310.0, "Browser", cause = Metric.GPS,
                causeValue = 540.0 * MIN, causeNormal = 62.0 * MIN),
            advice(Span.LONG, Rule.WEAK_SIGNAL, "system", Metric.WEAK_SIGNAL, 0.41, 0.12, "Mobile network",
                cellShare = 0.22, cellShareOther = 0.09, workdays = true),
        ),
        followed = listOf(
            followed(1, "org.example.chat", "Chat", Metric.BACKGROUND_DATA, FollowResult.Less(9_000_000.0, 3_000_000.0, 9)),
            followed(2, "org.example.maps", "Maps", Metric.BACKGROUND_DATA, FollowResult.Measuring(5_000_000.0, 3, 7)),
        ),
        adviceMissingDays = 0,
    )

    private fun changed(
        id: Long, setting: Setting, app: String, name: String, atMs: Long, certain: Boolean, metric: Metric, result: FollowResult,
    ) = ChangedUi(
        id, setting, "org.example.$app", name, "org.example.$app", atMs, SettingState.ALLOWED, certain,
        followed(id, "org.example.$app", name, metric, result),
    )

    /** With Shizuku: one change still being measured and an older one that helped. */
    val changed = advice.copy(
        canChange = true,
        followed = emptyList(),
        changes = listOf(
            changed(11, Setting.BACKGROUND_USE, "music", "Music", now - 60 * MIN, true, Metric.POWER,
                FollowResult.Measuring(5.0, 0, 7)),
            changed(12, Setting.BACKGROUND_DATA, "store", "Store", now - 11 * 24 * 60 * MIN, true, Metric.BACKGROUND_DATA,
                FollowResult.Less(4_000_000.0, 170_000.0, 28)),
        ),
    )

    val changedUnclear = changed.copy(changes = changed.changes.map { it.copy(certain = false) }.take(1))

    val adviceMissing = deep.copy(findings = emptyList(), adviceMissingDays = 9)

    val deepSystem = deep.copy(tab = ListTab.SYSTEM)

    /** A phone that does not name the capacity when new: the health row offers to enter it. */
    val noCapacityWhenNew = deep.copy(
        findings = emptyList(),
        health = deep.health!!.copy(
            healthPercent = null, designMah = null, suppliedMah = null, capacitySource = CapacitySource.CHARGE, runs = 0,
        ),
    )

    /** A phone that counts one of two cells: half the capacity after few cycles. */
    val halfCounted = deep.copy(
        findings = emptyList(),
        health = deep.health!!.copy(
            cycleCount = 20, capacityMah = 2510, healthPercent = null, halfCounted = true,
            capacitySource = CapacitySource.CHARGE, runs = 0,
        ),
    )

    val usageSystem = usage.copy(tab = ListTab.SYSTEM)

    /** On the charger for the last hour: the curve rises to the level of now. */
    val charging = deep.copy(
        plugged = true, levelPercent = 64, findings = emptyList(),
        timeline = deep.timeline!!.copy(points = deep.timeline!!.points.map {
            val into = ((it.timeMs - since) / MIN - 1050).toInt()
            if (into <= 0) it else it.copy(levelPercent = it.levelPercent + into * 33 / 60, plugged = true)
        }),
    )

    val dumpError = deep.copy(checkinFailure = "TIMEOUT", findings = emptyList())

    /** Just off the charger: deep values, but too little time on battery for shares. */
    val deepEarly: StartUiState = run {
        val apps = listOf(
            app("org.example.browser", null, 3 * MIN, MIN), app("org.example.chat", null, MIN, 2 * MIN),
            app("org.example.push", null, 0, MIN),
        )
        val parts = listOf(SystemReport(SystemPart.SCREEN, null, 12.0, 4 * MIN), SystemReport(SystemPart.CELL, null, 3.0, 2 * MIN))
        deep.copy(
            findings = emptyList(), timeline = null, apps = rows(apps), system = parts,
            report = report(Level.DEEP, apps, parts).copy(unpluggedMs = 9 * MIN, powerSource = null, sharesPending = true),
        )
    }

    val deepEarlySystem = deepEarly.copy(tab = ListTab.SYSTEM)

    /** A phone whose battery statistics name no processor charge anywhere. */
    // Without an estimate for the processor no app and no part has any charge for it.
    val deepNoCpu = deep.copy(
        findings = emptyList(),
        apps = deep.apps.map { it.copy(report = it.report.copy(components = it.report.components - "cpu")) },
        system = deep.system.map { it.copy(components = it.components - "cpu") },
        report = deep.report!!.copy(noCpu = true, cpuUnattributed = true),
    )

    /** A phone whose "Not attributed" is by far the largest value: every estimate is half as large. */
    private val restSystem = system.map {
        if (it.part == SystemPart.UNATTRIBUTED) it.copy(sharePercent = 47.0, powerMah = 1410.0)
        else if (it.part == SystemPart.SCREEN) it.copy(sharePercent = 9.0, powerMah = 270.0)
        else if (it.part == SystemPart.CELL) it.copy(sharePercent = 4.0, powerMah = 120.0)
        else if (it.part == SystemPart.ANDROID_SYSTEM) it.copy(sharePercent = 3.0, powerMah = 90.0, components = mapOf("cpu" to 60.0, "wifi" to 30.0))
        else it
    }

    val deepRest = deep.copy(
        findings = emptyList(),
        apps = deep.apps.map { it.copy(report = it.report.copy(sharePercent = it.report.sharePercent?.div(2), powerMah = it.report.powerMah?.div(2))) },
        system = restSystem,
        report = deep.report!!.copy(system = restSystem, drainedMah = 3000.0),
    )

    val deepRestSystem = deepRest.copy(tab = ListTab.SYSTEM)

    val systemRest get() = systemDeep.copy(
        part = SystemPart.UNATTRIBUTED, parts = restSystem, drainedMah = 3000.0, restScreenOffMah = 900.0,
        kernelWakelocks = emptyList(), wakeupReasons = emptyList(),
    )

    val systemRestNoCpu get() = systemRest.copy(
        noCpu = true, cpuUnattributed = true, parts = restSystem.map { it.copy(components = it.components - "cpu") },
    )

    val appEarly = appDeep.copy(
        findings = emptyList(), advice = AppAdviceUi(missingDays = 9), sharesPending = true, app = appDeep.app!!.copy(sharePercent = null),
        timeline = appDeep.timeline!!.copy(points = timeline(true).points, share = false, yMax = 100),
    )

    val noFindings get() = deep.copy(findings = emptyList())
    val fineFindings get() = noFindings.copy(
        fine = listOf(
            FineUi("app:org.example.pods", null, "LibrePods", "org.example.pods"),
            FineUi("rule:MODEM_ACTIVE", de.wg.metron.core.analysis.FindingKind.MODEM_ACTIVE),
        ),
    )

    /** The settings of an invented phone to which every tip applies. */
    val untidyPhone = PhoneState(
        alwaysOn = true, peakRefreshHz = 120.0, maxRefreshHz = 120.0, brightnessShare = 0.9, brightnessAuto = false,
        darkTheme = false, oled = true, screenTimeoutMs = 10L * 60_000, wifiScanAlways = true, bluetoothScanAlways = true,
    )

    private fun followedTip(kind: TipKind, result: TipResult) =
        FollowedTip(kind, now, java.time.LocalDate.of(2026, 12, 12), result)

    private val offeredTips = listOf(
        Tip(TipKind.ALWAYS_ON_DISPLAY, Saving(4.6, 9.2)),
        Tip(TipKind.REFRESH_RATE, Saving(2.1, 4.8)),
        Tip(TipKind.DARK_THEME, Saving(0.2, 1.6)),
        Tip(TipKind.SCREEN_TIMEOUT, null),
    )

    /** The findings page with its recommendations, four tips and two followed ones. */
    val tips = advice.copy(
        tips = TipsUi(
            untidyPhone, offeredTips,
            listOf(
                followedTip(TipKind.BRIGHTNESS, TipResult.Less(1.8, 4.4, 9)),
                followedTip(TipKind.WIFI_SCAN, TipResult.NoDifference(28)),
            ),
        ),
    )

    /** Only the tips, as on a phone with nothing else to say. */
    val tipsAlone = noFindings.copy(tips = tips.tips)

    /** Every result a followed tip can have. */
    val tipResults = noFindings.copy(
        tips = TipsUi(
            untidyPhone.copy(brightnessAuto = true),
            followed = listOf(
                followedTip(TipKind.ALWAYS_ON_DISPLAY, TipResult.Measuring(3, 7)),
                followedTip(TipKind.REFRESH_RATE, TipResult.More(1.0, 3.0, 28)),
                followedTip(TipKind.BRIGHTNESS, TipResult.Less(0.1, 2.6, 28)),
                followedTip(TipKind.DARK_THEME, TipResult.Undecided(28, 2.3)),
                followedTip(TipKind.SCREEN_TIMEOUT, TipResult.NotMeasurable),
                followedTip(TipKind.WIFI_SCAN, TipResult.Mixed(setOf(TipKind.ALWAYS_ON_DISPLAY, TipKind.BLUETOOTH_SCAN))),
                followedTip(TipKind.BLUETOOTH_SCAN, TipResult.NotEnoughBefore(4, 14)),
            ),
        ),
    )

}
