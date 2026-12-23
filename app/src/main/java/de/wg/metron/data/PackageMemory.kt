// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.content.Context
import android.content.res.Resources

/**
 * What the package service said about apps, asked once and kept until a package or the language changes.
 *
 * [changedSince] is `PackageManager.getChangedPackages`: null when nothing changed since the given number, else the
 * new number. Android raises it when a package is installed, updated or removed, and when a component is switched
 * on or off.
 */
class PackageMemory(private val changedSince: (Int) -> Int?, private val language: () -> String) {
    constructor(context: Context) : this(
        { context.packageManager.getChangedPackages(it)?.sequenceNumber },
        { languages(context) },
    )

    private val answers = HashMap<String, Any?>()
    private var number = 0
    private var spoken = ""

    /** Forgets everything when a package or the language changed since the last call. */
    @Synchronized
    fun refresh() {
        val changed = changedSince(number)
        val now = language()
        if (changed == null && now == spoken) return
        number = changed ?: number
        spoken = now
        answers.clear()
    }

    /** The answer to [question], from memory or else from [ask]. */
    @Synchronized
    @Suppress("UNCHECKED_CAST")
    fun <T> of(question: String, ask: () -> T): T =
        if (question in answers) answers[question] as T else ask().also { answers[question] = it }

    companion object {
        /** The number of the last change of a package since the phone started, and the languages. */
        fun state(context: Context): String =
            "${context.packageManager.getChangedPackages(0)?.sequenceNumber ?: 0} ${languages(context)}"

        private fun languages(context: Context) = Resources.getSystem().configuration.locales.toLanguageTags() + " " +
            context.resources.configuration.locales.toLanguageTags()
    }
}
