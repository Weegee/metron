// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import android.content.Context
import de.wg.metron.core.tips.TipKind
import de.wg.metron.core.tips.TipResult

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

    /** The final result of the change of row [id]: the days it rests on may be dropped later. */
    fun result(id: Long): TipResult? = preferences.getString("result.$id", null)?.let(::decode)

    fun keepResult(id: Long, result: TipResult) {
        encode(result)?.let { preferences.edit().putString("result.$id", it).apply() }
    }

    private fun encode(result: TipResult): String? = when (result) {
        is TipResult.Less -> "less;${result.days};${result.lowPercent};${result.highPercent}"
        is TipResult.More -> "more;${result.days};${result.lowPercent};${result.highPercent}"
        is TipResult.NoDifference -> "same;${result.days}"
        is TipResult.Undecided -> "open;${result.days};${result.atMostPercent ?: ""}"
        is TipResult.Mixed -> "mixed;${result.others.joinToString(",") { it.name }}"
        else -> null
    }

    private fun decode(text: String): TipResult? {
        val parts = text.split(';')
        fun number(i: Int) = parts.getOrNull(i)?.toDoubleOrNull()
        val days = parts.getOrNull(1)?.toIntOrNull()
        return when (parts[0]) {
            "less" -> if (days == null) null else TipResult.Less(number(2) ?: return null, number(3) ?: return null, days)
            "more" -> if (days == null) null else TipResult.More(number(2) ?: return null, number(3) ?: return null, days)
            "same" -> days?.let { TipResult.NoDifference(it) }
            "open" -> days?.let { TipResult.Undecided(it, number(2)) }
            "mixed" -> parts.getOrNull(1)?.split(',')
                ?.mapNotNull { name -> TipKind.entries.firstOrNull { it.name == name } }?.toSet()
                ?.takeIf { it.isNotEmpty() }?.let { TipResult.Mixed(it) }
            else -> null
        }
    }

    private fun key(kind: TipKind) = "known.${kind.name}"

    private companion object {
        const val HIDDEN = "hidden"
    }
}
