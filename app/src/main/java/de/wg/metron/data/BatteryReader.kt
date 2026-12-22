// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager

/** One reading of the battery; values the phone does not report are null. */
data class BatteryReading(
    val timeMs: Long, val levelPercent: Int, val chargeCounterUah: Long?, val currentNowUa: Long?,
    val currentAverageUa: Long?, val temperatureDeciC: Int?, val voltageMv: Int?, val plugged: Boolean,
    val status: Int, val health: Int, val cycleCount: Int?, val screenOn: Boolean,
)

/** Basic values that every app may read, without any grant. */
class BatteryReader(private val context: Context, private val clock: () -> Long = System::currentTimeMillis) {
    fun read(): BatteryReading {
        val manager = context.getSystemService(BatteryManager::class.java)
        val sticky = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        fun property(id: Int): Long? = manager?.getIntProperty(id)?.takeIf { it != Int.MIN_VALUE && it != 0 }?.toLong()
        fun extra(name: String): Int? = sticky?.getIntExtra(name, Int.MIN_VALUE)?.takeIf { it != Int.MIN_VALUE }
        val level = manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
            ?: run {
                val raw = extra(BatteryManager.EXTRA_LEVEL)
                val scale = extra(BatteryManager.EXTRA_SCALE)
                if (raw != null && scale != null && scale > 0) raw * 100 / scale else 0
            }
        return BatteryReading(
            timeMs = clock(),
            levelPercent = level,
            chargeCounterUah = property(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER),
            currentNowUa = property(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW),
            currentAverageUa = property(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE),
            temperatureDeciC = extra(BatteryManager.EXTRA_TEMPERATURE),
            voltageMv = extra(BatteryManager.EXTRA_VOLTAGE)?.takeIf { it > 0 },
            plugged = (extra(BatteryManager.EXTRA_PLUGGED) ?: 0) != 0,
            status = extra(BatteryManager.EXTRA_STATUS) ?: BatteryManager.BATTERY_STATUS_UNKNOWN,
            health = extra(BatteryManager.EXTRA_HEALTH) ?: BatteryManager.BATTERY_HEALTH_UNKNOWN,
            cycleCount = extra(BatteryManager.EXTRA_CYCLE_COUNT)?.takeIf { it >= 0 },
            screenOn = context.getSystemService(PowerManager::class.java)?.isInteractive ?: false,
        )
    }
}
