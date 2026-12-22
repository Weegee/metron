// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron

import android.Manifest
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Bundle
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.wg.metron.core.checkin.CheckinParser
import de.wg.metron.core.usage.UsageDumpParser
import de.wg.metron.data.AndroidLiveReader
import de.wg.metron.data.UsageReader
import java.util.concurrent.TimeUnit
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Device probe (plan 003): measures which data sources the app's own UID reaches after the adb grants.
 * Each test reports one line `probe: VERDICT NAME: DETAIL` and never fails; tools/probe.sh judges.
 * Only numbers are reported, never package names.
 */
@RunWith(AndroidJUnit4::class)
class ProbeTest {
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun report(verdict: String, name: String, detail: String) {
        val line = "probe: $verdict $name: $detail"
        Log.i("MetronProbe", line)
        InstrumentationRegistry.getInstrumentation().sendStatus(0, Bundle().apply { putString("stream", line + "\n") })
    }

    private fun granted(permission: String) =
        if (context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) "granted" else "denied"

    private fun runDumpsys(mode: String = "--checkin"): Triple<String?, Long, String?> {
        val start = System.nanoTime()
        return try {
            val process = ProcessBuilder("/system/bin/dumpsys", "batterystats", mode).redirectErrorStream(true).start()
            val out = StringBuilder()
            val reader = Thread { process.inputStream.bufferedReader().use { r -> out.append(r.readText()) } }
            reader.start()
            if (!process.waitFor(20, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                reader.join(1000)
                Triple(null, (System.nanoTime() - start) / 1_000_000, "timeout after 20 s")
            } else {
                reader.join(5000)
                Triple(out.toString(), (System.nanoTime() - start) / 1_000_000, null)
            }
        } catch (e: Exception) {
            Triple(null, (System.nanoTime() - start) / 1_000_000, e.javaClass.simpleName)
        }
    }

    @Test
    fun grants() {
        val dump = granted(Manifest.permission.DUMP)
        val stats = granted(Manifest.permission.BATTERY_STATS)
        val usage = granted(Manifest.permission.PACKAGE_USAGE_STATS)
        val users = granted(INTERACT_ACROSS_USERS)
        val verdict = if (listOf(dump, stats, usage, users).all { it == "granted" }) "PASS" else "FAIL"
        report(verdict, "grants", "DUMP=$dump BATTERY_STATS=$stats PACKAGE_USAGE_STATS=$usage INTERACT_ACROSS_USERS=$users")
    }

    @Test
    fun dumpsysAndParse() {
        val (text, ms, error) = runDumpsys()
        if (text == null) {
            report("FAIL", "dumpsys", "error=$error ms=$ms")
            report("SKIP", "parse", "no dump")
            return
        }
        val lines = text.lines()
        val denied = lines.any { it.startsWith("Permission Denial") || it.startsWith("java.lang.SecurityException") }
        val hasVersion = lines.any { it.startsWith("9,0,i,vers,") }
        report(if (hasVersion && !denied) "PASS" else "FAIL", "dumpsys", "lines=${lines.size} chars=${text.length} ms=$ms")
        // On failure the first lines are an error message, not data; they help to find the cause.
        if (!hasVersion || denied) report("INFO", "dumpsys", "head=" + lines.take(5).joinToString(" | ").take(400))
        val dump = CheckinParser.parse(text)
        val block = dump.current
        val uids = block?.uids?.size ?: 0
        val packages = block?.packagesByAppId?.values?.sumOf { it.size } ?: 0
        report(
            if (uids > 0) "PASS" else "FAIL", "parse",
            "version=${block?.checkinVersion} uids=$uids packages=$packages dropped=${dump.droppedLines} blocks=${dump.blocks.size}",
        )
    }

    /** Numbers only: which sections `--usage` has on this phone and whether they add up. */
    @Test
    fun usageDumpAndParse() {
        val (text, ms, error) = runDumpsys("--usage")
        if (text == null) {
            report("FAIL", "usage-dump", "error=$error ms=$ms")
            return
        }
        val dump = UsageDumpParser.parse(text)
        if (dump == null) {
            report("FAIL", "usage-dump", "no header, chars=${text.length} ms=$ms")
            return
        }
        val screen = dump.deviceMah["screen"] ?: 0.0
        val billed = dump.uidMah.values.sumOf { parts -> parts.filterKeys { it != "screen" }.values.sum() }
        report(
            if (dump.hasPowerStates && dump.uidMah.isNotEmpty()) "PASS" else "FAIL", "usage-dump",
            "drain=${dump.actualDrainMah} states=${dump.hasPowerStates} screen=${screen.toInt()} uids=${dump.uidMah.size} " +
                "billed=${billed.toInt()} dropped=${dump.droppedLines} ms=$ms",
        )
    }

    /** The sources of the battery health: what the phone reports and the capacity the maker built in. */
    @Test
    fun health() {
        val reader = AndroidLiveReader(context)
        val design = reader.designCapacityMah()
        report(if (design != null) "PASS" else "SKIP", "health", "design_mah=$design reported_percent=${reader.stateOfHealth()}")
    }

    @Test
    fun usage() {
        val now = System.currentTimeMillis()
        val manager = context.getSystemService(UsageStatsManager::class.java)
        val stats = manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - DAY_MS, now).orEmpty()
        report(if (stats.isNotEmpty()) "PASS" else "FAIL", "usage", "apps=${stats.size}")
    }

    /**
     * The walk over the usage events with a week of foreground services, as every refresh does it: the first
     * read of a process, then the next one, which keeps what it read before.
     */
    @Test
    fun lookback() {
        val reader = UsageReader(context)
        val now = System.currentTimeMillis()
        fun timed(): Pair<Int?, Long> {
            val start = System.nanoTime()
            val running = reader.walk(now - DAY_MS, now)?.services?.values?.count { it.openSinceMs != null }
            return running to (System.nanoTime() - start) / 1_000_000
        }
        val (running, first) = timed()
        val (_, again) = timed()
        report(if (running != null) "PASS" else "SKIP", "lookback", "running_services=$running first_ms=$first again_ms=$again")
    }

    @Test
    fun network() {
        val now = System.currentTimeMillis()
        val manager = context.getSystemService(NetworkStatsManager::class.java)
        try {
            var buckets = 0
            manager.querySummary(NetworkCapabilities.TRANSPORT_WIFI, null, now - DAY_MS, now).use { stats ->
                val bucket = NetworkStats.Bucket()
                while (stats.hasNextBucket()) {
                    stats.getNextBucket(bucket)
                    buckets++
                }
            }
            report(if (buckets > 0) "PASS" else "FAIL", "network", "buckets=$buckets")
        } catch (e: Exception) {
            report("FAIL", "network", "error=${e.javaClass.simpleName}")
        }
    }

    @Test
    fun battery() {
        val manager = context.getSystemService(BatteryManager::class.java)
        val current = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val counter = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        val capacity = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val cycles = sticky?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1) ?: -1
        val verdict = if (capacity in 0..100 && counter > 0) "PASS" else "FAIL"
        report(verdict, "battery", "current_ua=$current charge_counter_uah=$counter capacity=$capacity cycles=$cycles")
    }

    /** Whether the background restriction of other apps can be read; only counts, never names. */
    @Test
    fun backgroundRestriction() {
        val reader = AndroidLiveReader(context)
        val apps = context.packageManager.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
            .filter { it.packageName != context.packageName }
        val read = apps.map { reader.backgroundRestricted(it.packageName) }
        val restricted = read.count { it == true }
        val allowed = read.count { it == false }
        report(
            if (restricted + allowed > 0) "PASS" else "FAIL", "restriction",
            "apps=${apps.size} restricted=$restricted allowed=$allowed unknown=${read.count { it == null }}",
        )
    }

    @Test
    fun shizuku() {
        val installed = try {
            context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
        if (installed) report("PASS", "shizuku", "installed") else report("SKIP", "shizuku", "not installed")
    }

    private companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
        /** Not in the public Manifest.permission constants; dumpsys batterystats needs it. */
        const val INTERACT_ACROSS_USERS = "android.permission.INTERACT_ACROSS_USERS"
    }
}
