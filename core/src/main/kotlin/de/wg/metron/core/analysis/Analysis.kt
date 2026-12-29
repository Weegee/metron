// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.analysis

/** Builds the report of one range: lists per app and system part, drain and findings. */
object Analysis {
    /** Components of `--usage` that have a row of their own; all others are OTHER. */
    internal val USAGE_PARTS = mapOf(
        COMPONENT_SCREEN to SystemPart.SCREEN, "ambient_display" to SystemPart.SCREEN, "mobile_radio" to SystemPart.CELL,
        "wifi" to SystemPart.WIFI, "bluetooth" to SystemPart.BLUETOOTH, "gnss" to SystemPart.GNSS, "idle" to SystemPart.IDLE,
    )
    private const val COMPONENT_CPU = "cpu"

    /** The screen is a part of its own with all of it; the other parts only hold what no UID was billed for. */
    private val WHOLE_PARTS = setOf(COMPONENT_SCREEN, "ambient_display")

    /** Checkin labels whose charge is not also inside the UID values. Mobile, Wi-Fi and GPS are, mostly. */
    private val CHECKIN_PARTS = mapOf("scrn" to SystemPart.SCREEN, "idle" to SystemPart.IDLE)

    /** [capacityMah] is what the battery holds when full, learned or estimated; null when that cannot be told. */
    fun report(snapshots: List<SnapshotData>, range: Range, nowMs: Long, capacityMah: Int? = null): Report {
        val w = Windows.window(snapshots, range, nowMs)
            ?: return Report(range, nowMs, nowMs, Level.BASIC, emptyList(), null, null, null, null, null,
                emptyList(), emptyList(), emptyList(), Findings.locked(Level.BASIC))
        val deep = w.level == Level.DEEP && w.device != null
        val curve = w.points.map { LevelPoint(it.timeMs, it.levelPercent, it.plugged, it.screenOn) }
        val lists = if (deep) deepLists(w, capacityMah) else usageLists(w)
        val (apps, values, system) = lists
        val findings = Findings.evaluate(values, w.device, w.level, w.lengthMs, w.fromMs, w.radioScreenOffMs)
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
            powerSource = if (deep && !lists.pending) w.device!!.powerSource else null,
            sharesPending = lists.pending,
            noCpu = lists.noCpu,
            cpuUnattributed = lists.cpuUnattributed,
            drainedMah = lists.drainedMah,
            restScreenOffMah = lists.restScreenOffMah,
        )
    }

    private data class Lists(
        val apps: List<AppReport>, val values: List<AppValues>, val system: List<SystemReport>,
        val pending: Boolean = false, val noCpu: Boolean = false, val cpuUnattributed: Boolean = false,
        val drainedMah: Double? = null, val restScreenOffMah: Double? = null,
    )

    /** Below this, shares would only say which app happened to do something in a few minutes. */
    fun enoughForShares(device: DeviceTotals, baseMah: Double, capacityMah: Int?): Boolean =
        device.unpluggedMs >= Thresholds.SHARES_MIN_ON_BATTERY_MS &&
            (capacityMah == null || baseMah >= capacityMah * Thresholds.SHARES_MIN_CAPACITY_SHARE)

    /**
     * Shares of what the battery gave out. Nothing is counted twice: a UID has what it used itself, a part of the
     * system what no UID was billed for (the screen: all of it). What the battery gave out beyond that is named
     * "not attributed"; if the estimates add up to more, they are the whole. Nothing is ever scaled up.
     */
    private fun deepLists(w: Window, capacityMah: Int?): Lists {
        val device = w.device!!
        val source = device.powerSource
        val appUids = w.uids.filter { !isSystemUid(it.uid) }
        val systemUids = w.uids.filter { isSystemUid(it.uid) }
        val systemMah = systemUids.sumOf { it.powerMah }
        val parts = parts(device)
        val named = namedMah(w.uids, parts)
        val total = baseMah(w.uids, device, parts)
        val unattributed = total - named
        val enough = enoughForShares(device, total, capacityMah)
        val pending = source != null && !enough
        fun share(mah: Double): Double? = if (source != null && enough && total > 0) mah * 100 / total else null
        val apps = appUids.filter { it.isActive() }.map { u ->
            AppReport(
                key = keyOf(u), packages = u.packages, sharePercent = share(u.powerMah),
                powerMah = u.powerMah.takeIf { source != null },
                onScreenMs = u.topMs, backgroundMs = u.backgroundMs, foregroundServiceMs = u.foregroundServiceMs,
                cpuMs = u.cpuMs, partialWakelockMs = u.partialWakelockMs, longestWakelockMs = u.longestWakelockMs,
                wakeupAlarms = u.wakeupAlarms, jobCount = u.jobCount + u.syncCount, gpsMs = u.gpsMs,
                wifiScansBackground = u.wifiScanCountBackground, mobileBytes = u.mobileBytes, wifiBytes = u.wifiBytes,
                mobileBackgroundBytes = u.mobileBackgroundBytes, components = u.components,
            )
        }
        val values = appUids.map { u ->
            AppValues(keyOf(u), u.topMs, u.cpuMs, u.longestWakelockMs, u.partialWakelockMs, u.wakeupAlarms,
                u.wifiScanCountBackground, u.jobCount + u.syncCount, u.gpsMs, u.foregroundServiceMs, u.mobileBackgroundBytes)
        }
        if (source == null) return Lists(apps, values, emptyList())
        val system = parts.map { (part, components) ->
            val active = when (part) {
                SystemPart.SCREEN -> device.screenOnMs
                SystemPart.CELL -> device.mobileRadioActiveMs
                else -> null
            }
            val mah = components.values.sum()
            SystemReport(part, share(mah), mah, active, if (part == SystemPart.OTHER || components.size > 1) components else emptyMap())
        }.toMutableList()
        if (systemMah > 0) {
            val own = HashMap<String, Double>()
            for (u in systemUids) for ((name, mah) in u.components) own[name] = (own[name] ?: 0.0) + mah
            system += SystemReport(SystemPart.ANDROID_SYSTEM, share(systemMah), systemMah, null, own)
        }
        // What is left over has no time of its own: without shares there is nothing to say about it.
        if (unattributed > 0 && !pending) system += SystemReport(SystemPart.UNATTRIBUTED, share(unattributed), unattributed, null)
        // Android leaves a component out of the dump only when it estimates nothing for it, on the charger included.
        val noCpu = source == PowerSource.USAGE && device.componentMah.isNotEmpty() && COMPONENT_CPU !in device.componentMah
        // "Not attributed" is a gap, not a consumer: it stands last however large it is.
        val order = compareBy<SystemReport> { it.part == SystemPart.UNATTRIBUTED }
            .thenByDescending { it.sharePercent ?: 0.0 }.thenByDescending { it.activeMs ?: 0L }
        return Lists(apps, values, system.sortedWith(order), pending, noCpu, noCpu && !pending && unattributed > 0, total,
            if (unattributed > 0 && !pending) restScreenOff(device, unattributed) else null)
    }

    /**
     * The part of [rest] that arose with the screen off: what the counter saw then minus Android's estimates for that
     * time. Null when one of the two is missing, when [rest] does not come from the counter, or when the estimates of
     * one of the two states are larger than what the battery gave out in it: then the difference says nothing.
     */
    private fun restScreenOff(device: DeviceTotals, rest: Double): Double? {
        if (device.powerSource != PowerSource.USAGE || (device.dischargeMah ?: 0L) <= 0L) return null
        val off = (device.dischargeScreenOffMah ?: return null) - (device.screenOffEstimatedMah ?: return null)
        return off.takeIf { it >= 0 && it <= rest }
    }

    /** What 100 % of the battery use is: every UID and part, or what the battery gave out if that is more. */
    fun baseMah(uids: List<UidTotals>, device: DeviceTotals): Double = baseMah(uids, device, parts(device))

    private fun namedMah(uids: List<UidTotals>, parts: Map<SystemPart, Map<String, Double>>) =
        uids.sumOf { it.powerMah } + parts.values.sumOf { it.values.sum() }

    private fun baseMah(uids: List<UidTotals>, device: DeviceTotals, parts: Map<SystemPart, Map<String, Double>>): Double {
        val named = namedMah(uids, parts)
        if (device.powerSource != PowerSource.USAGE) return named
        // The counter runs on battery only. The drain of `--usage` falls again while the phone charges.
        val gaveOut = device.dischargeMah?.takeIf { it > 0 }?.toDouble() ?: device.drainMah ?: 0.0
        return maxOf(named, gaveOut)
    }

    /** Part of the system to its components with their charge. */
    private fun parts(device: DeviceTotals): Map<SystemPart, Map<String, Double>> {
        val parts = LinkedHashMap<SystemPart, LinkedHashMap<String, Double>>()
        fun add(part: SystemPart, name: String, mah: Double) {
            if (mah > 0) parts.getOrPut(part) { LinkedHashMap() }[name] = mah
        }
        when (device.powerSource) {
            PowerSource.USAGE -> for (name in device.componentMah.keys + device.appsMah.keys) {
                val all = device.componentMah[name] ?: 0.0
                val billed = device.appsMah[name] ?: 0.0
                add(USAGE_PARTS[name] ?: SystemPart.OTHER, name, if (name in WHOLE_PARTS) maxOf(all, billed) else all - billed)
            }
            PowerSource.CHECKIN -> for ((name, part) in CHECKIN_PARTS) add(part, name, device.componentMah[name] ?: 0.0)
            null -> Unit
        }
        return parts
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

    internal fun UidTotals.isActive() =
        powerMah > 0 || cpuMs > 0 || topMs > 0 || foregroundServiceMs > 0 || mobileBytes > 0 || wifiBytes > 0 || partialWakelockMs > 0

    /**
     * Package name, or "uid:N" when the UID is shared by several packages or has none, and for the UIDs of other
     * users: they share the package names of the main user and must stay apart.
     */
    fun keyOf(u: UidTotals): String =
        u.packages.singleOrNull()?.takeIf { it == SYSTEM_PACKAGE || u.uid < PER_USER_RANGE } ?: "uid:${u.uid}"

    /**
     * Null when the cable came or went between two readings, or the level rose without one being seen: nobody knows
     * when, so the time on battery is unknown.
     */
    private fun unpluggedClockMs(points: List<SnapshotData>): Long? {
        if (points.size < 2) return null
        if (points.zipWithNext().any { (a, b) -> a.plugged != b.plugged || chargedUnseen(a, b) }) return null
        return if (points.first().plugged) 0 else points.last().timeMs - points.first().timeMs
    }

    private fun round2(v: Double) = Math.round(v * 100) / 100.0
}
