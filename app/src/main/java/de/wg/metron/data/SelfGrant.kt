// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import de.wg.metron.data.shell.CommandId
import de.wg.metron.data.shell.ShizukuBridge

enum class GrantResult { DONE, NO_SHIZUKU, NOT_ALLOWED, REFUSED, UNCLEAR, OTHER_USER }

/** Gives Metron its reading rights for good, through Shizuku; judged by the rights themselves, not by the output. */
class SelfGrant(private val held: () -> Boolean, private val mainUser: Boolean, private val shell: Shell) {
    suspend fun grant(): GrantResult {
        if (held()) return GrantResult.DONE
        // `pm grant` without `--user` means the main user.
        if (!mainUser) return GrantResult.OTHER_USER
        for (command in CommandId.GRANTS) {
            val result = shell.run(command, null)
            if (result is ShizukuBridge.RunResult.Error) {
                if (held()) return GrantResult.DONE
                return when (result.reason) {
                    ShizukuBridge.Failure.NOT_RUNNING -> GrantResult.NO_SHIZUKU
                    ShizukuBridge.Failure.NO_PERMISSION -> GrantResult.NOT_ALLOWED
                    else -> GrantResult.UNCLEAR
                }
            }
        }
        return if (held()) GrantResult.DONE else GrantResult.REFUSED
    }
}
