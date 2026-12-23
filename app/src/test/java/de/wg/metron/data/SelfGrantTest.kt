// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import de.wg.metron.data.shell.CommandId
import de.wg.metron.data.shell.ShizukuBridge.Failure
import de.wg.metron.data.shell.ShizukuBridge.RunResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class SelfGrantTest {
    private val ran = mutableListOf<CommandId>()
    private var held = false

    /** Android takes the rights once all four commands have run. */
    private var takes = true
    private var failAt: CommandId? = null
    private var failure = Failure.TRANSPORT

    private val shell = Shell { command, target ->
        assertEquals(null, target)
        ran += command
        if (command == failAt) {
            RunResult.Error("invented", failure)
        } else {
            if (takes && ran.containsAll(CommandId.GRANTS)) held = true
            RunResult.Success("")
        }
    }

    private fun grant(mainUser: Boolean = true) = runBlocking { SelfGrant({ held }, mainUser, shell).grant() }

    @Test
    fun allFourRunInTurn() {
        assertEquals(GrantResult.DONE, grant())
        assertEquals(CommandId.GRANTS, ran)
    }

    @Test
    fun heldRightsNeedNoCommand() {
        held = true
        assertEquals(GrantResult.DONE, grant(mainUser = false))
        assertEquals(emptyList<CommandId>(), ran)
    }

    @Test
    fun shizukuIsOff() {
        failAt = CommandId.GRANT_DUMP
        failure = Failure.NOT_RUNNING
        assertEquals(GrantResult.NO_SHIZUKU, grant())
        assertEquals(listOf(CommandId.GRANT_DUMP), ran)
    }

    @Test
    fun shizukuDoesNotAllowIt() {
        failAt = CommandId.GRANT_DUMP
        failure = Failure.NO_PERMISSION
        assertEquals(GrantResult.NOT_ALLOWED, grant())
        assertEquals(listOf(CommandId.GRANT_DUMP), ran)
    }

    @Test
    fun androidDoesNotTakeIt() {
        takes = false
        assertEquals(GrantResult.REFUSED, grant())
        assertEquals(CommandId.GRANTS, ran)
    }

    @Test
    fun aFailureStopsAtTheThirdCommand() {
        failAt = CommandId.GRANT_USAGE_STATS
        assertEquals(GrantResult.UNCLEAR, grant())
        assertEquals(CommandId.GRANTS.take(3), ran)
    }

    @Test
    fun aFailureWithTheRightsHeldIsDone() {
        val late = Shell { _, _ ->
            held = true
            RunResult.Error("invented", Failure.TIMEOUT)
        }
        assertEquals(GrantResult.DONE, runBlocking { SelfGrant({ held }, true, late).grant() })
    }

    @Test
    fun anotherUserRunsNothing() {
        assertEquals(GrantResult.OTHER_USER, grant(mainUser = false))
        assertEquals(emptyList<CommandId>(), ran)
    }
}
