// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.content.Context
import android.content.res.Resources

/**
 * What the package service said about apps, asked once and kept until the package or the language changes.
 *
 * [changedSince] is `PackageManager.getChangedPackages`: null when nothing changed since the given number. Android
 * raises it when a package is installed, updated or removed, and when a component is switched on or off, which some
 * apps do all the time. So a change ends only the answers about the apps it names, and those about no single app.
 */
class PackageMemory(private val changedSince: (Int) -> Changed?, private val language: () -> String) {
    /** The number to ask with the next time, and the packages that changed until then. */
    data class Changed(val number: Int, val packages: Set<String>)

    constructor(context: Context) : this(
        { since -> context.packageManager.getChangedPackages(since)?.let { Changed(it.sequenceNumber, it.packageNames.toSet()) } },
        { languages(context) },
    )

    private val answers = HashMap<String, Any?>()
    private var number = 0
    private var spoken = ""

    /** Forgets what a package changed since the last call may have made wrong, and everything with a new language. */
    @Synchronized
    fun refresh() {
        val changed = changedSince(number)
        val now = language()
        if (changed != null) {
            number = changed.number
            answers.keys.removeAll { it.substringBefore(':') !in ABOUT_ONE_APP || it.substringAfter(':') in changed.packages }
        }
        if (now != spoken) answers.clear()
        spoken = now
    }

    /** The answer to [question], from memory or else from [ask]. One about a single app is "KIND:PACKAGE", see [ABOUT_ONE_APP]. */
    @Synchronized
    @Suppress("UNCHECKED_CAST")
    fun <T> of(question: String, ask: () -> T): T =
        if (question in answers) answers[question] as T else ask().also { answers[question] = it }

    companion object {
        /** The kinds of questions whose answer rests on the package they name and on nothing else. */
        private val ABOUT_ONE_APP = setOf("label", "vpn", "service", "set", "exact", "push")

        fun languages(context: Context) = Resources.getSystem().configuration.locales.toLanguageTags() + " " +
            context.resources.configuration.locales.toLanguageTags()
    }
}
