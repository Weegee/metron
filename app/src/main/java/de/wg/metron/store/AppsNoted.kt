// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * When the installed apps were last noted, and what the phone was like then. Reading every name costs a look into
 * every app, and each background run may be a new process that remembers nothing.
 */
class AppsNoted(private val preferences: SharedPreferences, private val stamp: () -> String?) {
    /** Runs [note] unless nothing changed since it last ran to its end, at most a day ago. */
    suspend fun unlessCurrent(nowMs: Long, note: suspend () -> Unit) {
        // Taken before the apps are read: a change in between is noted by the next run.
        val now = stamp()
        val current = now != null && now == preferences.getString(STAMP, null) &&
            nowMs - preferences.getLong(AT, 0) in 0 until ONE_DAY_MS
        if (current) return
        note()
        preferences.edit { putString(STAMP, now).putLong(AT, nowMs) }
    }

    private companion object {
        const val STAMP = "stamp"
        const val AT = "atMs"
        const val ONE_DAY_MS = 24L * 60 * 60 * 1000
    }
}
