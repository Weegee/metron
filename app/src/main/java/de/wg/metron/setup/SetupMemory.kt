// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.setup

import android.content.Context
import androidx.core.content.edit

/** What the phone cannot tell about the setup: the steps the person confirmed. It stays on the phone. */
class SetupMemory(context: Context) {
    private val preferences = context.getSharedPreferences("setup", Context.MODE_PRIVATE)

    val confirmed: Set<SetupStep>
        get() {
            val names = preferences.getStringSet(CONFIRMED, null).orEmpty()
            return SetupStep.entries.filter { it.name in names }.toSet()
        }

    fun confirm(step: SetupStep) = store(confirmed + step)

    fun forget(step: SetupStep) = store(confirmed - step)

    /** True once Metron has asked to show notifications during the setup. */
    var noticeAsked: Boolean
        get() = preferences.getBoolean(NOTICE_ASKED, false)
        set(value) = preferences.edit { putBoolean(NOTICE_ASKED, value) }

    private fun store(steps: Set<SetupStep>) = preferences.edit { putStringSet(CONFIRMED, steps.map { it.name }.toSet()) }

    private companion object {
        const val CONFIRMED = "confirmed"
        const val NOTICE_ASKED = "noticeAsked"
    }
}
