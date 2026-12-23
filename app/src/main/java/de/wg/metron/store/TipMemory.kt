// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import android.content.Context
import de.wg.metron.core.tips.TipKind

/** What the tips remember between two starts: the settings last seen, and the tips the person hid. */
class TipMemory(context: Context) {
    private val preferences = context.getSharedPreferences("tips", Context.MODE_PRIVATE)

    /** Whether the setting of [kind] was as suggested when last known; null: never known. */
    fun known(kind: TipKind): Boolean? =
        if (preferences.contains(key(kind))) preferences.getBoolean(key(kind), false) else null

    fun remember(kind: TipKind, asSuggested: Boolean) =
        preferences.edit().putBoolean(key(kind), asSuggested).apply()

    fun hidden(): Set<TipKind> {
        val names = preferences.getStringSet(HIDDEN, null).orEmpty()
        return TipKind.entries.filterTo(mutableSetOf()) { it.name in names }
    }

    fun setHidden(kind: TipKind, hidden: Boolean) {
        val kinds = if (hidden) hidden() + kind else hidden() - kind
        preferences.edit().putStringSet(HIDDEN, kinds.mapTo(mutableSetOf()) { it.name }).apply()
    }

    private fun key(kind: TipKind) = "known.${kind.name}"

    private companion object {
        const val HIDDEN = "hidden"
    }
}
