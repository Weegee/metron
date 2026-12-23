// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.store

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * What of the introduction was seen.
 *
 * @property seen ids of the steps seen; null until a tour was finished or ended.
 * @property at id of the step the first tour stood at when the app was closed.
 */
data class TourSeen(val seen: Set<String>?, val at: String?)

/** What the introduction remembers between two starts. It stays on the phone. */
class TourMemory(private val preferences: SharedPreferences) {
    constructor(context: Context) : this(context.getSharedPreferences("tour", Context.MODE_PRIVATE))

    /** Null when the state cannot be read. */
    fun read(): TourSeen? = try {
        TourSeen(preferences.getStringSet(SEEN, null)?.toSet(), preferences.getString(AT, null))
    } catch (_: ClassCastException) {
        null
    }

    /**
     * False when it could not be written: then no tour may start by itself, or it would come on every start. Hence
     * the answer of commit and not apply.
     */
    @SuppressLint("ApplySharedPref", "UseKtx")
    fun keepAt(id: String): Boolean {
        val editor = preferences.edit()
        editor.putString(AT, id)
        return editor.commit()
    }

    fun finish(ids: Collection<String>) {
        val all = read()?.seen.orEmpty() + ids
        preferences.edit {
            putStringSet(SEEN, all)
            remove(AT)
        }
    }

    private companion object {
        const val SEEN = "seen"
        const val AT = "at"
    }
}
