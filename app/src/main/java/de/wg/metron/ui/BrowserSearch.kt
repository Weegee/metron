// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.net.toUri

/** A web search that the default browser makes; Metron itself sends nothing and has no network permission. */
object BrowserSearch {
    /** Maker and model of the phone and [what] is looked for; a model that starts with its maker names it once. */
    fun term(maker: String, model: String, what: String): String {
        val phone = if (model.startsWith(maker, ignoreCase = true)) model else "$maker $model"
        return "$phone $what".trim()
    }

    /**
     * The results for [term] as a page in the default browser, one tap away; null without a browser. Not
     * `ACTION_WEB_SEARCH`: Vanadium and Chrome then only fill in the address bar and wait for another tap.
     */
    fun intent(context: Context, term: String): Intent? {
        val page = Intent(Intent.ACTION_VIEW, "https://duckduckgo.com/?q=${Uri.encode(term)}".toUri())
            .addCategory(Intent.CATEGORY_BROWSABLE)
        val flags = PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
        return page.takeIf { context.packageManager.resolveActivity(it, flags) != null }
    }
}
