// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import de.wg.metron.core.advice.Setting
import de.wg.metron.core.advice.SettingParser
import de.wg.metron.core.advice.SettingState
import de.wg.metron.data.shell.CommandId
import de.wg.metron.data.shell.ShellTarget
import de.wg.metron.data.shell.ShizukuBridge
import kotlinx.coroutines.delay

fun interface Shell {
    suspend fun run(command: CommandId, target: ShellTarget?): ShizukuBridge.RunResult
}

/** NOT_STARTED: the change could not be noted, so nothing was run. NOT_SAVED: it ran, but the result could not be noted. */
enum class ChangeProblem {
    NO_SHIZUKU, NOT_INSTALLED, PROTECTED, UNCLEAR, NOT_KEPT, NOT_TAKEN_BACK, NOT_STARTED, NOT_SAVED, INTERRUPTED
}

sealed interface SettingReading {
    /** [settled]: what Android acts on fits the setting. */
    data class Known(val state: SettingState, val settled: Boolean) : SettingReading
    data class Unknown(val problem: ChangeProblem) : SettingReading
}

/** Reads and sets one setting of one app through Shizuku, and reads again what became of it. */
class SettingControl(
    private val own: String, private val live: LiveReader, private val uidOf: (String) -> Int?,
    private val packagesOf: (Int) -> List<String> = { emptyList() }, private val shell: Shell,
    private val pause: suspend (Long) -> Unit = { delay(it) },
) {
    suspend fun read(setting: Setting, packageName: String): SettingReading {
        val target = target(packageName) ?: return refused(packageName)
        return look(setting, target)
    }

    /** The other packages with the same UID, sorted. */
    fun sharing(packageName: String): List<String> =
        uidOf(packageName)?.let(packagesOf).orEmpty().filter { it != packageName }.sorted()

    /** Runs the commands for [wanted] and returns what is read afterwards, whether it worked or not. */
    suspend fun set(setting: Setting, packageName: String, wanted: SettingState): SettingReading {
        val target = target(packageName) ?: return refused(packageName)
        // Taking a restriction back is allowed for every app.
        if (wanted == SettingState.RESTRICTED) {
            // Android restricts background data per UID, so one protected app among those sharing it is enough.
            val others = if (setting == Setting.BACKGROUND_DATA) sharing(packageName) else emptyList()
            if ((others + packageName).any { live.isProtected(it, own) }) {
                return SettingReading.Unknown(ChangeProblem.PROTECTED)
            }
        }
        val commands = commands(setting, wanted) ?: return SettingReading.Unknown(ChangeProblem.UNCLEAR)
        // An error says little: removing what is not there fails too. Only what is read afterwards counts.
        commands.forEach { shell.run(it, target) }
        var reading: SettingReading = SettingReading.Unknown(ChangeProblem.UNCLEAR)
        for (wait in PAUSES) {
            pause(wait)
            reading = look(setting, target)
            if (reading == SettingReading.Known(wanted, settled = true)) break
        }
        return reading
    }

    private fun target(packageName: String): ShellTarget? =
        uidOf(packageName)?.let { ShellTarget(packageName, it) }?.takeIf { it.isValid }

    private fun refused(packageName: String) = SettingReading.Unknown(
        if (uidOf(packageName) == null) ChangeProblem.NOT_INSTALLED else ChangeProblem.PROTECTED,
    )

    private fun commands(setting: Setting, wanted: SettingState): List<CommandId>? = when (setting) {
        Setting.BACKGROUND_USE -> when (wanted) {
            SettingState.RESTRICTED -> listOf(CommandId.EXEMPT_REMOVE, CommandId.BACKGROUND_OP_IGNORE)
            SettingState.ALLOWED -> listOf(CommandId.BACKGROUND_OP_ALLOW, CommandId.EXEMPT_REMOVE)
            SettingState.UNRESTRICTED -> listOf(CommandId.BACKGROUND_OP_ALLOW, CommandId.EXEMPT_ADD)
        }
        Setting.BACKGROUND_DATA -> when (wanted) {
            SettingState.RESTRICTED -> listOf(CommandId.DATA_BLOCK)
            SettingState.ALLOWED -> listOf(CommandId.DATA_UNBLOCK)
            SettingState.UNRESTRICTED -> null
        }
    }

    /** A command that failed, as the problem it is. */
    private class Failed(val problem: ChangeProblem) : Exception()

    private suspend fun output(command: CommandId, target: ShellTarget): String =
        when (val result = shell.run(command, target)) {
            is ShizukuBridge.RunResult.Success -> result.output
            is ShizukuBridge.RunResult.Error -> throw Failed(
                when (result.reason) {
                    ShizukuBridge.Failure.NOT_RUNNING, ShizukuBridge.Failure.NO_PERMISSION,
                    ShizukuBridge.Failure.BIND_FAILED -> ChangeProblem.NO_SHIZUKU
                    ShizukuBridge.Failure.TRANSPORT, ShizukuBridge.Failure.TIMEOUT,
                    ShizukuBridge.Failure.TOO_LARGE -> ChangeProblem.UNCLEAR
                },
            )
        }

    private suspend fun look(setting: Setting, target: ShellTarget): SettingReading = try {
        val state = when (setting) {
            Setting.BACKGROUND_USE -> SettingParser.backgroundUse(
                output(CommandId.BACKGROUND_OP, target), output(CommandId.EXEMPT_LIST, target), target.packageName,
            )
            Setting.BACKGROUND_DATA -> SettingParser.backgroundData(
                output(CommandId.DATA_BLOCKED_LIST, target), output(CommandId.DATA_FREE_LIST, target), target.uid,
            )
        }
        when {
            state == null -> SettingReading.Unknown(ChangeProblem.UNCLEAR)
            setting == Setting.BACKGROUND_DATA -> SettingReading.Known(state, settled = true)
            else -> SettingReading.Known(state, SettingParser.agrees(output(CommandId.RESTRICTION_LEVEL, target), state))
        }
    } catch (failed: Failed) {
        SettingReading.Unknown(failed.problem)
    }

    private companion object {
        /** Android recalculates the level with a delay. */
        val PAUSES = listOf(0L, 300L, 700L, 1500L)
    }
}
