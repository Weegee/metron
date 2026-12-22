// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.NetworkCapabilities
import de.wg.metron.data.shell.PrivilegeChecker

data class UidTraffic(val uid: Int, val mobileBytes: Long, val wifiBytes: Long, val mobileBackgroundBytes: Long, val wifiBackgroundBytes: Long)

/** Mobile and Wi-Fi bytes per UID, split into foreground and background; needs usage access. */
class NetworkReader(private val context: Context) {
    /** null without usage access. */
    fun traffic(fromMs: Long, toMs: Long): List<UidTraffic>? {
        if (!PrivilegeChecker.hasUsageStats(context)) return null
        val manager = context.getSystemService(NetworkStatsManager::class.java) ?: return null
        val totals = HashMap<Int, LongArray>() // mobile, wifi, mobile background, wifi background
        return try {
            sum(manager, NetworkCapabilities.TRANSPORT_CELLULAR, fromMs, toMs, totals, 0)
            sum(manager, NetworkCapabilities.TRANSPORT_WIFI, fromMs, toMs, totals, 1)
            totals.entries.sortedBy { it.key }.map { (uid, v) -> UidTraffic(uid, v[0], v[1], v[2], v[3]) }
        } catch (_: SecurityException) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }

    private fun sum(manager: NetworkStatsManager, transport: Int, fromMs: Long, toMs: Long, totals: HashMap<Int, LongArray>, index: Int) {
        manager.querySummary(transport, null, fromMs, toMs).use { stats ->
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                val bytes = bucket.rxBytes + bucket.txBytes
                val v = totals.getOrPut(bucket.uid) { LongArray(4) }
                v[index] += bytes
                if (bucket.state != NetworkStats.Bucket.STATE_FOREGROUND) v[index + 2] += bytes
            }
        }
    }
}
