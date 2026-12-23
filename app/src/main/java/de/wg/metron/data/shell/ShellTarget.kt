// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data.shell

/** The app a command is about. Checked in the helper too: nothing else becomes part of a command. */
data class ShellTarget(val packageName: String, val uid: Int) {
    val isValid: Boolean get() = uid in APP_UIDS && packageName.length <= MAX_LENGTH && NAME.matches(packageName)

    companion object {
        /** Apps of the first user; the commands above act on that user. */
        val APP_UIDS = 10_000..19_999
        private const val MAX_LENGTH = 223
        private val NAME = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
    }
}
