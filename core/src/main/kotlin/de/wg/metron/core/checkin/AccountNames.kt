// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.checkin

/**
 * The checkin text without account names. Early Android 14 (android-14.0.0_r1 to r27) names a sync
 * "provider/account type/account name", and an account name is often an e-mail address. The name stands in the sync
 * lines, in the wakelock of the sync and in the job that runs it. All of it from the second slash on is cut.
 */
fun withoutAccountNames(checkin: String): String = checkin.lineSequence().joinToString("\n", transform = ::cleaned)

private const val TYPE = 3
private const val NAME = 4
private const val SYNC_WAKELOCK = "*sync*/"
private const val JOB_WAKELOCK = "*job*/"
/** A job that runs a sync is named like the sync plus ":android", in its wakelock with "#job id" behind that. */
private val SYNC_JOB_END = Regex(""":android(#[0-9]+)?$""")

private fun cleaned(line: String): String {
    // version, uid, category, type, name, the rest
    val fields = line.split(',', limit = NAME + 2)
    if (fields.size <= NAME) return line
    return when (fields[TYPE]) {
        "sy" -> quoted(line, ::syncName)
        "jb", "jbc" -> quoted(line, ::jobName)
        // Wakelock names are written without quotes, their commas replaced.
        "wl" -> fields.toMutableList().also { it[NAME] = wakelockName(it[NAME]) }.joinToString(",")
        else -> line
    }
}

/** [change] applied between the first and the last quotation mark: an account name may hold commas and quotes. */
private fun quoted(line: String, change: (String) -> String): String {
    val open = line.indexOf('"')
    val close = line.lastIndexOf('"')
    if (open < 0 || close <= open) return line
    return line.substring(0, open + 1) + change(line.substring(open + 1, close)) + line.substring(close)
}

private fun wakelockName(name: String) = when {
    name.startsWith(SYNC_WAKELOCK) -> SYNC_WAKELOCK + syncName(name.removePrefix(SYNC_WAKELOCK))
    name.startsWith(JOB_WAKELOCK) -> JOB_WAKELOCK + jobName(name.removePrefix(JOB_WAKELOCK))
    else -> name
}

private fun syncName(name: String): String {
    val second = name.indexOf('/', name.indexOf('/') + 1)
    return if (second < 0) name else name.substring(0, second)
}

private fun jobName(name: String): String {
    val end = SYNC_JOB_END.find(name) ?: return name
    return syncName(name.substring(0, end.range.first)) + end.value
}
