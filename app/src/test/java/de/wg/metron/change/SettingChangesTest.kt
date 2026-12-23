// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.change

import android.app.AppOpsManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.core.advice.Setting
import de.wg.metron.core.advice.Setting.BACKGROUND_DATA
import de.wg.metron.core.advice.Setting.BACKGROUND_USE
import de.wg.metron.core.advice.SettingState.ALLOWED
import de.wg.metron.core.advice.SettingState.RESTRICTED
import de.wg.metron.core.advice.SettingState.UNRESTRICTED
import de.wg.metron.data.AndroidLiveReader
import de.wg.metron.data.ChangeProblem
import de.wg.metron.data.InventedPhone
import de.wg.metron.data.LiveReader
import de.wg.metron.data.ServiceState
import de.wg.metron.data.SettingControl
import de.wg.metron.data.shell.CommandId
import de.wg.metron.store.ChangeDao
import de.wg.metron.store.MetronDatabase
import de.wg.metron.store.ReactionEntity
import de.wg.metron.store.SettingChangeEntity
import de.wg.metron.store.SnapshotRepository
import de.wg.metron.ui.installApps
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class SettingChangesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder(context, MetronDatabase::class.java).allowMainThreadQueries().build()
    private val repository = SnapshotRepository(
        db = db, readBattery = { error("not read") }, readAccess = { error("not read") }, readUsage = { _, _ -> null },
        readTraffic = { _, _ -> null },
        dumpsys = object : de.wg.metron.data.DumpsysRunner {
            override suspend fun batterystatsCheckin() = error("not read")
            override suspend fun batterystatsUsage() = error("not read")
        },
        packagesForUid = { emptyList() }, lastCheckinFile = File(context.cacheDir, "unused"), clock = { 500 },
    )
    private val phone = InventedPhone()
    private val app = "org.example.sync"
    private var installed = true
    private var vpn = false
    private var restricted: Boolean? = null
    private val live = object : LiveReader {
        override fun services(fromMs: Long, toMs: Long): Map<String, ServiceState>? = null
        override fun backgroundRestricted(packageName: String): Boolean? = restricted
        override fun isVpnApp(packageName: String) = vpn
    }
    private val control = SettingControl("de.wg.metron", live, { if (installed && it == app) 10123 else null }, shell = phone) {}
    private val changes = SettingChanges(repository, control) { 100 }

    @After
    fun close() = db.close()

    private fun reaction() = ReactionEntity(0, "FOLLOWED", "WEEK", "MORE_POWER", null, "POWER", app, 1, 1, 2.0, null)

    private fun restrict(setting: Setting = BACKGROUND_USE) = runBlocking { changes.restrict(setting, app, reaction()) }

    private fun endLifted(withShizuku: Boolean = true) = runBlocking { changes.endLifted(live, withShizuku) }

    private fun takeBack(id: Long) = runBlocking { changes.takeBack(id) }

    private fun open() = runBlocking { repository.changes.observeOpen().first() }

    private fun row(id: Long = 1) = runBlocking { repository.changes.byId(id) }

    private fun reactions() = runBlocking { db.days().observeReactions().first() }

    @Test
    fun aChangeIsKeptAndMeasured() {
        assertEquals(ChangeResult.Done(RESTRICTED), restrict())
        val row = open().single()
        assertEquals("ALLOWED" to "RESTRICTED", row.stateBefore to row.stateAfter)
        assertEquals(100L, row.atMs)
        assertEquals(reactions().single().id, row.reactionId)
    }

    @Test
    fun whatIsAlreadySetIsNotSetAgain() {
        phone.mode = "ignore"
        phone.fixedLevel = "adaptive_bucket"
        assertEquals(ChangeResult.Failed(ChangeProblem.UNCLEAR), restrict())
        assertEquals(emptyList<CommandId>(), phone.writes)
        assertEquals(emptyList<SettingChangeEntity>(), open())
    }

    @Test
    fun whatAndroidActsOnAlreadyIsAlreadyThere() {
        phone.mode = "ignore"
        assertEquals(ChangeResult.Already(RESTRICTED), restrict())
        assertNull(row())
    }

    /** The app was exempt, and Metron ended after the first of two commands. */
    @Test
    fun aRetryAfterABreakKeepsTheStateBeforeTheFirstTry() {
        phone.listed = true
        phone.endsAfter = 1
        assertEquals(ChangeResult.Failed(ChangeProblem.INTERRUPTED), restrict())
        phone.shizuku = true
        phone.endsAfter = -1
        assertEquals(ChangeResult.Done(RESTRICTED), restrict())
        val row = open().single()
        assertEquals("UNRESTRICTED", row.stateBefore)
        takeBack(row.id)
        assertTrue(phone.listed)
        assertEquals("allow", phone.mode)
    }

    /** Both commands ran, only nobody read it: the retry finds it done and measures from now on. */
    @Test
    fun aRetryThatFindsItDoneFinishesTheOpenRow() {
        phone.endsAfter = 2
        assertEquals(ChangeResult.Failed(ChangeProblem.INTERRUPTED), restrict())
        phone.shizuku = true
        phone.endsAfter = -1
        phone.writes.clear()
        assertEquals(ChangeResult.Done(RESTRICTED), restrict())
        assertEquals(emptyList<CommandId>(), phone.writes)
        val row = open().single()
        assertEquals("ALLOWED" to "RESTRICTED", row.stateBefore to row.stateAfter)
        assertEquals(reactions().single().id, row.reactionId)
    }

    @Test
    fun aMissingAppOrShizukuChangesNothing() {
        installed = false
        assertEquals(ChangeResult.Gone, restrict())
        installed = true
        phone.shizuku = false
        assertEquals(ChangeResult.Failed(ChangeProblem.NO_SHIZUKU), restrict())
        assertNull(row())
    }

    @Test
    fun aProtectedAppRunsNoCommand() {
        vpn = true
        assertEquals(ChangeResult.Failed(ChangeProblem.PROTECTED), restrict())
        assertEquals(emptyList<CommandId>(), phone.writes)
        assertEquals(ChangeDao.FAILED, row()!!.undoneHow)
    }

    @Test
    fun withoutARowNothingRuns() {
        db.openHelper.writableDatabase.execSQL("DROP TABLE setting_change")
        assertEquals(ChangeResult.Failed(ChangeProblem.NOT_STARTED), restrict())
        assertEquals(emptyList<CommandId>(), phone.writes)
    }

    @Test
    fun aResultThatCannotBeSavedLeavesTheRowOpen() {
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER no_update BEFORE UPDATE ON setting_change BEGIN SELECT RAISE(ABORT, 'full'); END",
        )
        assertEquals(ChangeResult.Failed(ChangeProblem.NOT_SAVED), restrict())
        assertNull(open().single().stateAfter)
    }

    @Test
    fun whatAndroidDoesNotTakeIsPutBack() {
        phone.accepts = false
        assertEquals(ChangeResult.Failed(ChangeProblem.NOT_KEPT), restrict())
        assertEquals(ChangeDao.FAILED, row()!!.undoneHow)
        assertEquals(emptyList<ReactionEntity>(), reactions())
    }

    @Test
    fun shizukuEndingBetweenTheCommandsLeavesTheRowVisible() {
        phone.endsAfter = 1
        assertEquals(ChangeResult.Failed(ChangeProblem.INTERRUPTED), restrict())
        assertNull(open().single().stateAfter)
    }

    @Test
    fun shizukuEndingWhileTakingBackKeepsTheRowOpen() {
        restrict()
        phone.endsAfter = phone.writes.size + 1
        assertEquals(ChangeResult.Failed(ChangeProblem.INTERRUPTED), takeBack(1))
        assertEquals(1, open().size)
    }

    @Test
    fun takingBackReturnsToTheStateBefore() {
        phone.listed = true
        assertEquals(ChangeResult.Done(RESTRICTED), restrict())
        assertEquals(ChangeResult.Done(UNRESTRICTED), takeBack(1))
        assertEquals(true to "allow", phone.listed to phone.mode)
        assertEquals(ChangeDao.TAKEN_BACK, row()!!.undoneHow)
        assertEquals(500L, row()!!.undoneMs)
        assertEquals(emptyList<ReactionEntity>(), reactions())
        assertEquals(ChangeResult.Gone, takeBack(1))
        assertEquals(ChangeResult.Gone, takeBack(99))
    }

    @Test
    fun aChangeTakenBackByHandIsOnlyNoted() {
        restrict()
        phone.mode = "allow"
        val written = phone.writes.size
        assertEquals(ChangeResult.Already(ALLOWED), takeBack(1))
        assertEquals(written, phone.writes.size)
        assertEquals(ChangeDao.BY_HAND, row()!!.undoneHow)
    }

    @Test
    fun theRowOfAnAppThatIsGoneCloses() {
        restrict()
        installed = false
        assertEquals(ChangeResult.Gone, takeBack(1))
        assertEquals(ChangeDao.GONE, row()!!.undoneHow)
    }

    @Test
    fun aLevelThatStaysKeepsTheRowOpen() {
        restrict()
        phone.lag = 100
        assertEquals(ChangeResult.Failed(ChangeProblem.NOT_TAKEN_BACK), takeBack(1))
        assertEquals(1, open().size)
    }

    @Test
    fun withoutShizukuTheRowStays() {
        restrict()
        phone.shizuku = false
        assertEquals(ChangeResult.Failed(ChangeProblem.NO_SHIZUKU), takeBack(1))
        assertEquals(1, open().size)
    }

    @Test
    fun namesNobodyKnowsAreLeftAlone() {
        runBlocking { repository.startChange(SettingChangeEntity(0, "SOMETHING", app, 1, "ALLOWED", "RESTRICTED")) }
        assertEquals(ChangeResult.Failed(ChangeProblem.UNCLEAR), takeBack(1))
        assertNotNull(open().single())
    }

    @Test
    fun byHandEndsAChange() {
        restrict()
        runBlocking { changes.tookBackByHand(1) }
        assertEquals(ChangeDao.BY_HAND, row()!!.undoneHow)
    }

    @Test
    fun batteryUseLiftedInAndroidEndsTheChangeWithoutShizuku() {
        restrict()
        for (answer in listOf(null, true)) {
            restricted = answer
            endLifted()
            assertEquals(1, open().size)
        }
        restricted = false
        phone.shizuku = false
        endLifted(withShizuku = false)
        assertEquals(ChangeDao.BY_HAND, row()!!.undoneHow)
    }

    @Test
    fun backgroundDataLiftedInAndroidEndsTheChangeOnlyWhenRead() {
        assertEquals(ChangeResult.Done(RESTRICTED), restrict(BACKGROUND_DATA))
        endLifted()
        assertEquals(1, open().size)
        phone.blocked = false
        endLifted(withShizuku = false)
        assertEquals(1, open().size)
        phone.shizuku = false
        endLifted()
        assertEquals(1, open().size)
        phone.shizuku = true
        endLifted()
        assertEquals(ChangeDao.BY_HAND, row()!!.undoneHow)
    }

    @Test
    fun aChangeNobodyReadAsMadeStaysListed() {
        runBlocking {
            repository.startChange(SettingChangeEntity(0, "BACKGROUND_USE", app, 1, "ALLOWED", "RESTRICTED"))
            val data = repository.startChange(SettingChangeEntity(0, "BACKGROUND_DATA", app, 1, "ALLOWED", "RESTRICTED"))
            repository.finishChange(data, "ALLOWED", null)
        }
        restricted = false
        endLifted()
        assertEquals(2, open().size)
    }

    /** The op Metron sets through Shizuku is the one the app reads itself. */
    @Test
    fun androidSaysWhetherTheRestrictionStillHolds() {
        installApps(context, app)
        val uid = context.packageManager.getApplicationInfo(app, PackageManager.ApplicationInfoFlags.of(0)).uid
        val appOps = shadowOf(context.getSystemService(AppOpsManager::class.java))
        fun op(mode: Int) = appOps.setMode("android:run_any_in_background", uid, app, mode)
        val reader = AndroidLiveReader(context)
        restrict()
        op(AppOpsManager.MODE_IGNORED)
        assertEquals(true, reader.backgroundRestricted(app))
        runBlocking { changes.endLifted(reader, withShizuku = false) }
        assertEquals(1, open().size)
        op(AppOpsManager.MODE_ALLOWED)
        runBlocking { changes.endLifted(reader, withShizuku = false) }
        assertEquals(ChangeDao.BY_HAND, row()!!.undoneHow)
    }
}
