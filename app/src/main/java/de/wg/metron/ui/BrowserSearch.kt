// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.app.SearchManager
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
     * The search for [term]: as a web search where the default browser takes one, so that the person's own search
     * engine is used, else as a page of DuckDuckGo. Null without a browser.
     */
    fun intent(context: Context, term: String): Intent? {
        val manager = context.packageManager
        val anyPage = Intent(Intent.ACTION_VIEW, "https://".toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
        val flags = PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
        val browser = manager.resolveActivity(anyPage, flags)?.activityInfo?.packageName ?: return null
        // Without a default browser this is the system's chooser, which takes no search: the page asks which one.
        val search = Intent(Intent.ACTION_WEB_SEARCH).setPackage(browser).putExtra(SearchManager.QUERY, term)
        if (manager.resolveActivity(search, flags) != null) return search
        return Intent(Intent.ACTION_VIEW, "https://duckduckgo.com/?q=${Uri.encode(term)}".toUri())
            .addCategory(Intent.CATEGORY_BROWSABLE)
    }
}
