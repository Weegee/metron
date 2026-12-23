// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.tips

import de.wg.metron.core.advice.Proof
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE
private const val CAPACITY = 5000.0
private val START = LocalDate.of(2026, 11, 2)

class TipRulesTest {
    /** Half a day on battery: 2 h screen on, 10 h off, 400 mAh for the screen; per 24 h twice as much. */
    private fun day(
        i: Int, lengthMs: Long = 12 * HOUR, screenOn: Long? = 2 * HOUR, screenOff: Long? = 10 * HOUR,
        screen: Double? = 400.0,
    ) = UseDay(START.plusDays(i.toLong()), lengthMs, screenOn, screenOff, screen, 1000, 1100.0)

    private val week = List(7) { day(it) }

    private val unreadable = PhoneState(null, null, null, null, null, null, null, null, null, null)

    /** Every setting as suggested. */
    private val good = PhoneState(false, 60.0, 120.0, 0.4, false, true, true, 30_000, false, false)

    /** No setting as suggested. */
    private val bad = PhoneState(true, 120.0, 120.0, 1.0, false, false, true, 10 * MINUTE, true, true)

    private fun tips(
        state: PhoneState, days: List<UseDay> = week, capacity: Double? = CAPACITY, hidden: Set<TipKind> = emptySet(),
    ) = TipRules.tips(state, days, capacity, hidden)

    private fun only(state: PhoneState, days: List<UseDay> = week) = tips(state, days).single()

    private fun assertSaving(low: Double, high: Double, tip: Tip) {
        val saving = tip.saving!!
        assertEquals(low, saving.lowPercent, 0.001)
        assertEquals(high, saving.highPercent, 0.001)
    }

    @Test
    fun nothingWhenUnreadableOrAlreadySet() {
        assertEquals(emptyList<Tip>(), tips(unreadable))
        assertEquals(emptyList<Tip>(), tips(good))
    }

    @Test
    fun theLargestProvenSavingFirstThenTheOthersInTheirOrder() {
        val found = tips(bad)
        // Always-on 26 * 20, refresh rate 800 * 0.2298, brightness 800 * 0.2172, dark theme 800 * 0.09 mAh.
        assertEquals(
            listOf(
                TipKind.ALWAYS_ON_DISPLAY, TipKind.REFRESH_RATE, TipKind.BRIGHTNESS, TipKind.DARK_THEME,
                TipKind.SCREEN_TIMEOUT, TipKind.WIFI_SCAN, TipKind.BLUETOOTH_SCAN,
            ),
            found.map { it.kind },
        )
        found.forEach { assertEquals(it.kind.name, it.kind.evidence.proof == Proof.PROVEN, it.saving != null) }
    }

    @Test
    fun aHiddenKindDoesNotAppear() {
        assertEquals(emptyList<Tip>(), tips(bad, hidden = TipKind.entries.toSet()))
        assertEquals(6, tips(bad, hidden = setOf(TipKind.REFRESH_RATE)).size)
    }

    @Test
    fun alwaysOnDisplay() {
        // 20 h screen off per 24 h * 26 mA = 520 mAh = 10.4 % of 5000 mAh; low is half of it.
        assertSaving(5.2, 10.4, only(good.copy(alwaysOn = true)))
        assertEquals(emptyList<Tip>(), tips(good.copy(alwaysOn = null)))
    }

    @Test
    fun refreshRate() {
        // 800 mAh per 24 h = 16 % of 5000; low 16 * (1 - 1.037/1.108) = 1.025, high 16 * (1 - 553/718) = 3.677.
        assertSaving(1.025, 3.677, only(good.copy(peakRefreshHz = 119.88)))
        assertSaving(1.025, 3.677, only(good.copy(peakRefreshHz = Double.POSITIVE_INFINITY)))
        // Nothing was measured at 90 Hz.
        assertEquals(emptyList<Tip>(), tips(good.copy(peakRefreshHz = 90.0)))
        assertEquals(emptyList<Tip>(), tips(good.copy(peakRefreshHz = 60.000004)))
        assertEquals(emptyList<Tip>(), tips(good.copy(peakRefreshHz = 120.0, maxRefreshHz = 60.0)))
        assertEquals(emptyList<Tip>(), tips(good.copy(peakRefreshHz = 120.0, maxRefreshHz = null)))
    }

    @Test
    fun brightness() {
        // At 100 %: 1 - 1.46/1.865 = 0.21716; of 16 % that is 3.475, and half of it 1.737.
        assertSaving(1.737, 3.475, only(good.copy(brightnessShare = 1.0)))
        // At 75 %: the energy is 1.6625; 1 - 1.46/1.6625 = 0.12180; of 16 % that is 1.949.
        assertSaving(0.974, 1.949, only(good.copy(brightnessShare = 0.75)))
        assertEquals(emptyList<Tip>(), tips(good.copy(brightnessShare = 0.74)))
        assertEquals(emptyList<Tip>(), tips(good.copy(brightnessShare = 1.0, brightnessAuto = true)))
        assertEquals(emptyList<Tip>(), tips(good.copy(brightnessShare = 1.0, brightnessAuto = null)))
    }

    @Test
    fun darkTheme() {
        // 16 % of the battery for the screen: 1.4 % of it is 0.224, 9 % is 1.44.
        assertSaving(0.224, 1.44, only(good.copy(darkTheme = false)))
        assertEquals(emptyList<Tip>(), tips(good.copy(darkTheme = false, oled = false)))
        assertEquals(emptyList<Tip>(), tips(good.copy(darkTheme = false, oled = null)))
    }

    @Test
    fun aSavingBelowOnePercentIsNotNamed() {
        // 200 mAh per 12 h = 8 % per day; dark theme saves at most 0.72 %.
        val little = List(7) { day(it, screen = 200.0) }
        assertEquals(emptyList<Tip>(), tips(good.copy(darkTheme = false), little))
    }

    @Test
    fun screenTimeoutNeedsALongTimeoutAndAnHourOfScreen() {
        val long = good.copy(screenTimeoutMs = 2 * MINUTE + 1)
        assertNull(only(long).saving)
        assertEquals(TipKind.SCREEN_TIMEOUT, only(long).kind)
        assertEquals(emptyList<Tip>(), tips(good.copy(screenTimeoutMs = 2 * MINUTE)))
        assertEquals(1, tips(long, List(7) { day(it, screenOn = 30 * MINUTE) }).size)
        assertEquals(emptyList<Tip>(), tips(long, List(7) { day(it, screenOn = 30 * MINUTE - 1) }))
        assertEquals(emptyList<Tip>(), tips(long, week.drop(1)))
    }

    @Test
    fun scansWhenOn() {
        assertEquals(Tip(TipKind.WIFI_SCAN, null), only(good.copy(wifiScanAlways = true)))
        assertEquals(Tip(TipKind.BLUETOOTH_SCAN, null), only(good.copy(bluetoothScanAlways = true), emptyList()))
    }

    @Test
    fun withoutAWeekOfDaysOrACapacityNoProvenTipAppears() {
        val scans = listOf(TipKind.WIFI_SCAN, TipKind.BLUETOOTH_SCAN)
        val short = week.drop(1) + day(7, lengthMs = 4 * HOUR - 1)
        assertEquals(scans, tips(bad, short).map { it.kind })
        val unknown = week.drop(1) + day(7, screenOn = null, screenOff = null, screen = null)
        assertEquals(scans, tips(bad, unknown).map { it.kind })
        listOf(null, 0.0, Double.NaN).forEach { capacity ->
            assertTrue(tips(bad, capacity = capacity).all { it.saving == null })
        }
    }

    @Test
    fun theUseIsTheMedianOfTheLast28ValidDays() {
        // 28 recent days with 400 mAh after 40 older ones with 4000; one outlier does not move the median.
        val days = List(40) { day(it, screen = 4000.0) } + List(28) { day(40 + it) } + day(68, screen = 9000.0)
        assertSaving(0.224, 1.44, only(good.copy(darkTheme = false), days.shuffled(java.util.Random(1))))
    }
}
