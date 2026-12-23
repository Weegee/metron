// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.core.tips.PhoneState
import de.wg.metron.core.tips.TipKind
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TipChangesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder(context, MetronDatabase::class.java).allowMainThreadQueries().build()
    private val memory = TipMemory(context)
    private val changes = TipChanges(db.tips(), memory) { ZoneOffset.UTC }

    @After
    fun close() = db.close()

    private val unknown = PhoneState(null, null, null, null, null, null, null, null, null, null)
    private val on = unknown.copy(alwaysOn = true)
    private val off = unknown.copy(alwaysOn = false)

    private suspend fun rows() = db.tips().all()

    @Test
    fun theFirstCallOnlyRemembers() = runTest {
        changes.note(off.copy(wifiScanAlways = true), 1)
        assertTrue(rows().isEmpty())
        assertEquals(true, memory.known(TipKind.ALWAYS_ON_DISPLAY))
        assertEquals(false, memory.known(TipKind.WIFI_SCAN))
        assertNull(memory.known(TipKind.BRIGHTNESS))
    }

    @Test
    fun aChangeOpensARowAndSettingItBackEndsIt() = runTest {
        changes.note(on, 1)
        changes.note(off, DayRows.START_OF_TODAY)
        changes.note(off, DayRows.START_OF_TODAY + 1)
        val opened = TipChangeEntity(
            1, "ALWAYS_ON_DISPLAY", DayRows.START_OF_TODAY, DayRows.TODAY.toEpochDay(),
        )
        assertEquals(listOf(opened), rows())
        changes.note(on, DayRows.START_OF_TODAY + 2)
        assertEquals(listOf(opened.copy(endedMs = DayRows.START_OF_TODAY + 2)), rows())
        changes.note(off, DayRows.START_OF_TODAY + 3)
        assertEquals(2, rows().size)
        assertNull(rows().last().endedMs)
    }

    @Test
    fun anUnknownValueChangesNothing() = runTest {
        changes.note(on, 1)
        changes.note(unknown, 2)
        assertTrue(rows().isEmpty())
        changes.note(off, 3)
        changes.note(unknown, 4)
        assertNull(rows().single().endedMs)
    }

    @Test
    fun brightnessBetweenChangesNothing() = runTest {
        fun manual(share: Double) = unknown.copy(brightnessShare = share, brightnessAuto = false)
        changes.note(manual(0.9), 1)
        changes.note(manual(0.6), 2)
        assertTrue(rows().isEmpty())
        changes.note(manual(0.5), 3)
        changes.note(manual(0.7), 4)
        assertNull(rows().single().endedMs)
        changes.note(manual(0.75), 5)
        assertEquals(5L, rows().single().endedMs)
        changes.note(unknown.copy(brightnessShare = 0.9, brightnessAuto = true), 6)
        assertEquals(2, rows().size)
    }

    @Test
    fun hiddenKindsAreRememberedAndStillNoted() = runTest {
        memory.setHidden(TipKind.ALWAYS_ON_DISPLAY, true)
        memory.setHidden(TipKind.WIFI_SCAN, true)
        memory.setHidden(TipKind.WIFI_SCAN, false)
        assertEquals(setOf(TipKind.ALWAYS_ON_DISPLAY), TipMemory(context).hidden())
        changes.note(on, 1)
        changes.note(off, 2)
        assertEquals(1, rows().size)
    }
}
