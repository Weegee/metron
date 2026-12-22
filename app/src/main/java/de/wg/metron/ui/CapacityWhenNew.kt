// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The capacity when new that the person entered, in mAh; null without one. It stays on the phone. */
class CapacityWhenNew(context: Context) {
    private val preferences = context.getSharedPreferences("battery", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(preferences.getInt(KEY, 0).takeIf { it in ACCEPTED })
    val entered: StateFlow<Int?> get() = state

    fun set(mah: Int?) {
        preferences.edit { if (mah == null) remove(KEY) else putInt(KEY, mah) }
        state.value = mah
    }

    companion object {
        /** What the dialog accepts. */
        val ACCEPTED = 1000..30_000
        private const val KEY = "capacityWhenNewMah"
    }
}
