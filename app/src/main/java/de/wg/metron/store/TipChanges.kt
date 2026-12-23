// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import de.wg.metron.core.tips.PhoneState
import de.wg.metron.core.tips.TipKind
import de.wg.metron.core.tips.TipRules
import java.time.Instant
import java.time.ZoneId

/** Keeps since when settings are as the tips suggest, whoever changed them. */
class TipChanges(
    private val dao: TipDao,
    private val memory: TipMemory,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    /**
     * Compares [state] with what was last known. A setting that became as suggested opens a row, one set back ends it.
     * What is seen for the first time is only remembered, and what cannot be told changes nothing.
     */
    suspend fun note(state: PhoneState, now: Long) {
        TipKind.entries.forEach { kind ->
            val asSuggested = TipRules.asSuggested(kind, state) ?: return@forEach
            val before = memory.known(kind)
            if (before == asSuggested) return@forEach
            if (before != null) {
                if (asSuggested) {
                    val day = Instant.ofEpochMilli(now).atZone(zone()).toLocalDate().toEpochDay()
                    dao.start(TipChangeEntity(kind = kind.name, atMs = now, epochDay = day))
                } else {
                    dao.end(kind.name, now)
                }
            }
            // After the row: when writing it fails, the next reading finds the change again.
            memory.remember(kind, asSuggested)
        }
    }
}
