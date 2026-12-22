// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

/** Builds the report of one range: lists per app and system part, drain and findings. */
object Analysis {
    /** Power components that are no app; every other component is already part of the UIDs. */
    private val SYSTEM_COMPONENTS = linkedMapOf(
        "scrn" to SystemPart.SCREEN, "cell" to SystemPart.CELL, "wifi" to SystemPart.WIFI,
        "blue" to SystemPart.BLUETOOTH, "gnss" to SystemPart.GNSS, "idle" to SystemPart.IDLE,
    )

    fun report(snapshots: List<SnapshotData>, range: Range, nowMs: Long): Report {
        val w = Windows.window(snapshots, range, nowMs)
            ?: return Report(range, nowMs, nowMs, Level.BASIC, emptyList(), null, null, null, null, null,
                emptyList(), emptyList(), emptyList(), Findings.locked(Level.BASIC))
        val deep = w.level == Level.DEEP && w.device != null
        val curve = w.points.map { LevelPoint(it.timeMs, it.levelPercent, it.plugged, it.screenOn) }
        val (apps, values, system) = if (deep) deepLists(w) else usageLists(w)
        val findings = Findings.evaluate(values, w.device, w.level, w.lengthMs, w.fromMs)
        return Report(
            range = range, fromMs = w.fromMs, toMs = w.toMs, level = w.level, levelCurve = curve,
            drainPercentPerHour = Windows.drainPerHour(w.points)?.let(::round2),
            drainScreenOffPercentPerHour = if (deep) Windows.drainScreenOffPerHour(w.points)?.let(::round2) else null,
            unpluggedMs = if (deep) w.device!!.unpluggedMs else unpluggedClockMs(w.points),
            screenOnMs = if (deep) w.device!!.screenOnMs else null,
            screenOffMs = if (deep) w.device!!.screenOffMs else null,
            apps = apps.sortedWith(
                compareByDescending<AppReport> { it.sharePercent ?: -1.0 }
                    .thenByDescending { it.onScreenMs + it.foregroundServiceMs }
                    .thenBy { it.key },
            ),
            system = system,
            findings = findings,
            lockedFindingKinds = Findings.locked(w.level),
        )
    }

    private data class Lists(val apps: List<AppReport>, val values: List<AppValues>, val system: List<SystemReport>)

    private fun deepLists(w: Window): Lists {
        val device = w.device!!
        val appUids = w.uids.filter { !isSystemUid(it.uid) }
        val systemMah = w.uids.filter { isSystemUid(it.uid) }.sumOf { it.powerMah }
        val componentMah = SYSTEM_COMPONENTS.mapNotNull { (name, part) -> device.componentMah[name]?.let { part to it } }
        val total = w.uids.sumOf { it.powerMah } + componentMah.sumOf { it.second }
        fun share(mah: Double) = if (total > 0) mah * 100 / total else 0.0
        val apps = appUids.filter { it.isActive() }.map { u ->
            AppReport(
                key = keyOf(u), packages = u.packages, sharePercent = share(u.powerMah), powerMah = u.powerMah,
                onScreenMs = u.topMs, backgroundMs = u.backgroundMs, foregroundServiceMs = u.foregroundServiceMs,
                cpuMs = u.cpuMs, partialWakelockMs = u.partialWakelockMs, longestWakelockMs = u.longestWakelockMs,
                wakeupAlarms = u.wakeupAlarms, jobCount = u.jobCount + u.syncCount, gpsMs = u.gpsMs,
                wifiScansBackground = u.wifiScanCountBackground, mobileBytes = u.mobileBytes, wifiBytes = u.wifiBytes,
                mobileBackgroundBytes = u.mobileBackgroundBytes,
            )
        }
        val values = appUids.map { u ->
            AppValues(keyOf(u), u.topMs, u.cpuMs, u.longestWakelockMs, u.partialWakelockMs, u.wakeupAlarms,
                u.wifiScanCountBackground, u.jobCount + u.syncCount, u.gpsMs, u.foregroundServiceMs, u.mobileBackgroundBytes)
        }
        val system = componentMah.map { (part, mah) ->
            val active = when (part) {
                SystemPart.SCREEN -> device.screenOnMs
                SystemPart.CELL -> device.mobileRadioActiveMs
                else -> null
            }
            SystemReport(part, share(mah), mah, active)
        } + SystemReport(SystemPart.ANDROID_SYSTEM, share(systemMah), systemMah, null)
        return Lists(apps, values, system.sortedByDescending { it.sharePercent ?: 0.0 })
    }

    private fun usageLists(w: Window): Lists {
        val byPackage = w.slices.filter { it.packageName != SYSTEM_PACKAGE }.groupBy { it.packageName }
        val apps = byPackage.map { (pkg, slices) ->
            AppReport(
                key = pkg, packages = listOf(pkg), sharePercent = null, powerMah = null,
                onScreenMs = slices.sumOf { it.foregroundMs }, backgroundMs = null,
                foregroundServiceMs = slices.sumOf { it.foregroundServiceMs }, cpuMs = null, partialWakelockMs = null,
                longestWakelockMs = null, wakeupAlarms = null, jobCount = null, gpsMs = null, wifiScansBackground = null,
                mobileBytes = slices.sumOf { it.mobileBytes }, wifiBytes = slices.sumOf { it.wifiBytes },
                mobileBackgroundBytes = slices.sumOf { it.mobileBackgroundBytes },
            )
        }.filter { it.onScreenMs + it.foregroundServiceMs + it.mobileBytes + it.wifiBytes > 0 }
        val values = apps.map {
            AppValues(it.key, it.onScreenMs, null, null, null, null, null, null, null, it.foregroundServiceMs, it.mobileBackgroundBytes)
        }
        return Lists(apps, values, emptyList())
    }

    private fun UidTotals.isActive() =
        powerMah > 0 || cpuMs > 0 || topMs > 0 || foregroundServiceMs > 0 || mobileBytes > 0 || wifiBytes > 0 || partialWakelockMs > 0

    /** Package name, or "uid:N" when the UID is shared by several packages or has none. */
    private fun keyOf(u: UidTotals): String = u.packages.singleOrNull() ?: "uid:${u.uid}"

    private fun unpluggedClockMs(points: List<SnapshotData>): Long? {
        var time = 0L
        for (i in 1 until points.size) if (!points[i - 1].plugged && !points[i].plugged) time += points[i].timeMs - points[i - 1].timeMs
        return if (points.size > 1) time else null
    }

    private fun round2(v: Double) = Math.round(v * 100) / 100.0
}
