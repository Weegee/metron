// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.data.shell.ShizukuBridge
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DefaultDumpsysRunnerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val sample = "9,0,i,vers,36,214,X,X\n9,10101,l,cpu,1,2,0\n"

    private class FixedAccess(context: Context, private val state: AccessState) : AccessDetector(context) {
        override fun current() = state
    }

    private val adb = AccessState(false, true, true, true, false, false, false)
    private val none = AccessState(true, false, false, false, false, false, false)

    private fun runner(state: AccessState, starter: ProcessStarter) =
        DefaultDumpsysRunner(context, FixedAccess(context, state), ShizukuBridge(context), starter)

    @Test
    fun adbGrantReturnsTheText() = runTest {
        var argv: List<String>? = null
        val result = runner(adb) { a, _, _ -> argv = a; ProcessOutput.Completed(sample) }.batterystatsCheckin()
        assertTrue(result is DumpResult.Success)
        result as DumpResult.Success
        assertEquals(sample, result.text)
        assertEquals(DeepSource.ADB_GRANT, result.source)
        assertEquals(listOf("/system/bin/dumpsys", "batterystats", "--checkin"), argv)
    }

    @Test
    fun theUsageCommandIsTheOtherFixedOne() = runTest {
        var argv: List<String>? = null
        runner(adb) { a, _, _ -> argv = a; ProcessOutput.Completed(sample) }.batterystatsUsage()
        assertEquals(listOf("/system/bin/dumpsys", "batterystats", "--usage"), argv)
    }

    @Test
    fun timeoutIsReported() = runTest {
        val result = runner(adb) { _, _, _ -> ProcessOutput.TimedOut }.batterystatsCheckin()
        assertEquals(DumpFailure.TIMEOUT, (result as DumpResult.Failure).reason)
    }

    @Test
    fun refusalIsReported() = runTest {
        val result = runner(adb) { _, _, _ -> ProcessOutput.Completed("Permission Denial: can't dump BatteryStats\n") }
            .batterystatsCheckin()
        assertEquals(DumpFailure.REFUSED, (result as DumpResult.Failure).reason)
    }

    @Test
    fun tooLargeIsReported() = runTest {
        val result = runner(adb) { _, _, _ -> ProcessOutput.TooLarge }.batterystatsCheckin()
        assertEquals(DumpFailure.TOO_LARGE, (result as DumpResult.Failure).reason)
    }

    @Test
    fun withoutAccessNothingRuns() = runTest {
        var started = false
        val result = runner(none) { _, _, _ -> started = true; ProcessOutput.Completed(sample) }.batterystatsCheckin()
        assertEquals(DumpFailure.NO_ACCESS, (result as DumpResult.Failure).reason)
        assertEquals(false, started)
    }

    @Test
    fun systemStarterRunsWithoutShell() {
        val out = SystemProcessStarter.run(listOf("/system/bin/does-not-exist"), 1000, 100)
        assertTrue(out is ProcessOutput.Error)
    }
}
