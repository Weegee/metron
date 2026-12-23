// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.core.tips.PhoneState
import de.wg.metron.core.tips.TipKind
import de.wg.metron.core.tips.TipResult
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TipSourceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder(context, MetronDatabase::class.java).allowMainThreadQueries().build()
    private val memory = TipMemory(context)
    private var state = PhoneState(true, 120.0, 120.0, 0.9, false, false, true, 30_000, false, false)
    private val source = TipSource(db, memory, { state }, { DayRows.START_OF_TODAY }) { ZoneOffset.UTC }
    private val today = DayRows.TODAY.toEpochDay()

    /** The change lies this many days back. */
    private val since = 11L

    @After
    fun close() = db.close()

    @Before
    fun capacity() = runTest {
        db.snapshots().insertSnapshot(
            DayRows.plain(DayRows.START_OF_TODAY - DayRows.HOUR, "DEEP").copy(learnedCapacityMah = 5000),
            emptyList(), emptyList(), emptyList(),
        )
    }

    /** Twenty days before the change and ten after it, with less drain with the screen on after it. */
    private suspend fun days(level: String = "DEEP", source: String = "CHECKIN", since: Long = this.since) {
        for (back in 1L..since + 20) {
            if (back == since) continue
            val screenOn = (2 + back % 5) * DayRows.HOUR
            val perScreenHour = if (back < since) 150 else 300
            val drain = 100 * 24 + perScreenHour * screenOn / DayRows.HOUR
            db.days().keep(
                DayEntity(
                    today - back, level, source, DayRows.DAY, 50, screenOn, DayRows.DAY - screenOn, null, null, null,
                    null, null, 3000.0, 1500.0, null, drain,
                ),
                emptyList(),
            )
        }
    }

    private suspend fun changed(kind: TipKind, daysBack: Long) = db.tips().start(
        TipChangeEntity(
            kind = kind.name, atMs = DayRows.START_OF_TODAY - daysBack * DayRows.DAY, epochDay = today - daysBack,
        ),
    )

    private suspend fun result(kind: TipKind) = source.followed(DayRows.TODAY).single { it.kind == kind }.result

    @Test
    fun theTipsComeFromTheStateTheDaysAndTheCapacity() = runTest {
        days()
        val kinds = source.tips(DayRows.TODAY).map { it.kind }
        assertTrue(kinds.toString(), TipKind.ALWAYS_ON_DISPLAY in kinds && TipKind.REFRESH_RATE in kinds)
        memory.setHidden(TipKind.REFRESH_RATE, true)
        assertEquals(kinds - TipKind.REFRESH_RATE, source.tips(DayRows.TODAY).map { it.kind })
        state = state.copy(alwaysOn = false)
        assertTrue(source.tips(DayRows.TODAY).none { it.kind == TipKind.ALWAYS_ON_DISPLAY })
    }

    @Test
    fun aFallAfterAChangeIsNamed() = runTest {
        days()
        changed(TipKind.REFRESH_RATE, since)
        val followed = source.followed(DayRows.TODAY).single()
        assertEquals(DayRows.TODAY.minusDays(since), followed.day)
        assertTrue(followed.result.toString(), followed.result is TipResult.Less)
        assertEquals(10, (followed.result as TipResult.Less).days)
    }

    @Test
    fun changesWithinTheSameDaysLeaveAllMixed() = runTest {
        days()
        changed(TipKind.REFRESH_RATE, since)
        changed(TipKind.BRIGHTNESS, since - 3)
        changed(TipKind.WIFI_SCAN, since)
        assertEquals(TipResult.Mixed(setOf(TipKind.BRIGHTNESS, TipKind.WIFI_SCAN)), result(TipKind.REFRESH_RATE))
        assertEquals(TipResult.Mixed(setOf(TipKind.REFRESH_RATE, TipKind.WIFI_SCAN)), result(TipKind.BRIGHTNESS))
        assertEquals(TipResult.Mixed(setOf(TipKind.REFRESH_RATE, TipKind.BRIGHTNESS)), result(TipKind.WIFI_SCAN))
    }

    @Test
    fun aChangedTimeoutDoesNotMix() = runTest {
        days()
        changed(TipKind.REFRESH_RATE, since)
        changed(TipKind.SCREEN_TIMEOUT, since)
        assertTrue(result(TipKind.REFRESH_RATE) is TipResult.Less)
    }

    @Test
    fun theDaysOfAnEarlierTryAreNotTheTimeBefore() = runTest {
        days()
        changed(TipKind.REFRESH_RATE, since + 12)
        db.tips().end(TipKind.REFRESH_RATE.name, DayRows.START_OF_TODAY - (since + 2) * DayRows.DAY)
        changed(TipKind.REFRESH_RATE, since)
        assertEquals(TipResult.NotEnoughBefore(9, 14), result(TipKind.REFRESH_RATE))
    }

    @Test
    fun aChangeSetBackWithinTheDaysStillMixes() = runTest {
        days()
        changed(TipKind.DARK_THEME, since + 40)
        db.tips().end(TipKind.DARK_THEME.name, DayRows.START_OF_TODAY - (since + 5) * DayRows.DAY)
        changed(TipKind.REFRESH_RATE, since)
        assertEquals(TipResult.Mixed(setOf(TipKind.DARK_THEME)), result(TipKind.REFRESH_RATE))
        assertEquals(1, source.followed(DayRows.TODAY).size)
    }

    @Test
    fun aChangeBeforeTheDaysDoesNotMix() = runTest {
        days()
        changed(TipKind.BRIGHTNESS, since + 40)
        changed(TipKind.REFRESH_RATE, since)
        assertTrue(result(TipKind.REFRESH_RATE) is TipResult.Less)
    }

    @Test
    fun daysOfAnotherSourceAreNotCompared() = runTest {
        days()
        for (back in 1L until since) {
            val day = db.days().days(today - back, today - back).single()
            db.days().keep(day.copy(powerSource = "USAGE"), emptyList())
        }
        changed(TipKind.REFRESH_RATE, since)
        assertEquals(TipResult.Measuring(0, 7), result(TipKind.REFRESH_RATE))
    }

    @Test
    fun withoutDaysThereIsNotEnoughBefore() = runTest {
        changed(TipKind.REFRESH_RATE, since)
        assertEquals(TipResult.NotEnoughBefore(0, 14), result(TipKind.REFRESH_RATE))
    }

    @Test
    fun theFinalResultOutlivesTheDaysItRestsOn() = runTest {
        days(since = 40)
        changed(TipKind.REFRESH_RATE, 40)
        val final = result(TipKind.REFRESH_RATE) as TipResult.Judged
        assertEquals(28, final.days)
        db.days().deleteBefore(today - 30)
        assertEquals(final, result(TipKind.REFRESH_RATE))
    }
}
