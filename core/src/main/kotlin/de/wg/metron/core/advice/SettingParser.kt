// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.advice

/** What `appops`, `deviceidle`, `netpolicy` and `am` say, as far as Metron understands it. */
object SettingParser {
    private const val OP = "RUN_ANY_IN_BACKGROUND:"
    private const val BLOCKED = "Restrict background blacklisted UIDs:"
    private const val FREE = "Restrict background whitelisted UIDs:"
    private val EXEMPT_LINE = Regex("[a-z-]+,[^,]+,\\d+")
    private val LEVEL = Regex("[a-z_]+")

    /** null: a state Metron does not know; it then changes nothing. */
    fun backgroundUse(op: String, exemptList: String, packageName: String): SettingState? {
        val lines = op.lines().map { it.trim() }
        // A mode of the whole UID stands above that of the package.
        val uidMode = lines.firstOrNull { it.startsWith("Uid mode:") && OP in it }?.substringAfter(OP)
        val own = lines.firstOrNull { it.startsWith(OP) }?.removePrefix(OP)
        val none = lines.takeIf { "No operations." in it }
            ?.firstOrNull { it.startsWith("Default mode:") }?.substringAfter(':')
        val mode = (uidMode ?: own ?: none)?.trim()?.takeWhile { it.isLetter() } ?: return null

        val list = exemptList.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (list.isEmpty() || !list.all { EXEMPT_LINE.matches(it) }) return null
        val types = list.map { it.split(',') }.filter { it[1] == packageName }.map { it[0] }
        // Only the person's own entry can be changed.
        if ("system" in types || "system-excidle" in types) return null
        val listed = "user" in types
        return when (mode) {
            "ignore" -> if (listed) null else SettingState.RESTRICTED
            "allow", "default" -> if (listed) SettingState.UNRESTRICTED else SettingState.ALLOWED
            else -> null
        }
    }

    /** null also for an app with unrestricted mobile data: blocking it would lose that exception. */
    fun backgroundData(blockedList: String, freeList: String, uid: Int): SettingState? {
        val blocked = uids(blockedList, BLOCKED) ?: return null
        val free = uids(freeList, FREE) ?: return null
        return when (uid) {
            in free -> null
            in blocked -> SettingState.RESTRICTED
            else -> SettingState.ALLOWED
        }
    }

    private fun uids(output: String, head: String): Set<Int>? {
        val line = output.lines().map { it.trim() }.firstOrNull { it.startsWith(head) } ?: return null
        val rest = line.removePrefix(head).trim()
        if (rest == "none" || rest.isEmpty()) return emptySet()
        val words = rest.split(Regex("\\s+"))
        return words.mapNotNull { it.toIntOrNull() }.takeIf { it.size == words.size }?.toSet()
    }

    /** Whether the level Android acts on fits [state]; appops alone can say otherwise for over an hour. */
    fun agrees(level: String, state: SettingState): Boolean {
        val word = level.trim()
        if (!LEVEL.matches(word)) return false
        return if (state == SettingState.RESTRICTED) {
            word == "background_restricted" || word == "stopped"
        } else {
            word != "background_restricted"
        }
    }
}
