// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import de.wg.metron.data.shell.CommandId
import de.wg.metron.data.shell.ShellTarget
import de.wg.metron.data.shell.ShizukuBridge

/** An invented phone that answers like the commands do. */
class InventedPhone : Shell {
    var mode = "allow"
    var listed = false
    var blocked = false
    var free = false
    var shizuku = true
    /** Shizuku stops after this many commands that change something. */
    var endsAfter = -1
    var accepts = true
    /** How many readings the level lags behind; a large number never follows. */
    var lag = 0
    private var level = "adaptive_bucket"
    private var left = 0
    val writes = mutableListOf<CommandId>()

    /** A level Android keeps whatever appops says. */
    var fixedLevel: String? = null

    override suspend fun run(command: CommandId, target: ShellTarget?): ShizukuBridge.RunResult {
        if (!shizuku) return ShizukuBridge.RunResult.Error("not running", ShizukuBridge.Failure.NOT_RUNNING)
        val app = "org.example.sync"
        val output = when (command) {
            CommandId.BACKGROUND_OP -> "RUN_ANY_IN_BACKGROUND: $mode\n"
            CommandId.EXEMPT_LIST -> "system,org.example.core,10001\n" + if (listed) "user,$app,10123\n" else ""
            CommandId.RESTRICTION_LEVEL -> {
                if (left > 0) left-- else level = if (mode == "ignore") "background_restricted" else "adaptive_bucket"
                fixedLevel ?: level
            }
            CommandId.DATA_BLOCKED_LIST -> "Restrict background blacklisted UIDs: " + if (blocked) "10123 " else "none"
            CommandId.DATA_FREE_LIST -> "Restrict background whitelisted UIDs: " + if (free) "10123 " else "none"
            else -> {
                writes += command
                if (accepts) change(command)
                if (writes.size == endsAfter) shizuku = false
                ""
            }
        }
        return ShizukuBridge.RunResult.Success(output)
    }

    private fun change(command: CommandId) {
        when (command) {
            CommandId.BACKGROUND_OP_IGNORE -> mode = "ignore"
            CommandId.BACKGROUND_OP_ALLOW -> mode = "allow"
            CommandId.EXEMPT_ADD -> listed = true
            CommandId.EXEMPT_REMOVE -> listed = false
            CommandId.DATA_BLOCK -> blocked = true
            CommandId.DATA_UNBLOCK -> blocked = false
            else -> {}
        }
        left = lag
    }
}
