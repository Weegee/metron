// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** How long daily values are kept, as the person chose it. */
class DayRetention(context: Context) {
    private val preferences = context.getSharedPreferences("days", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(preferences.getInt(KEY, DEFAULT).takeIf { it in CHOICES } ?: DEFAULT)
    val days: StateFlow<Int> get() = state

    fun set(days: Int) {
        preferences.edit { putInt(KEY, days) }
        state.value = days.takeIf { it in CHOICES } ?: DEFAULT
    }

    companion object {
        /** 3 and 6 months, 1, 2 and 5 years. */
        val CHOICES = listOf(90, 180, 365, 730, 1825)
        const val DEFAULT = 730
        private const val KEY = "keepDays"
    }
}
