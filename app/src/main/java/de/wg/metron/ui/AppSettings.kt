// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.edit
import de.wg.metron.core.advice.FixPage
import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.core.tips.TipKind
import de.wg.metron.data.AccessDetector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The settings page a recommendation names, or the next best where the phone lacks it. */
object AppSettings {
    /** Android Settings opens the battery page of one app with this action; the SDK does not list it. */
    const val ACTION_APP_BATTERY = "android.settings.VIEW_ADVANCED_POWER_USAGE_DETAIL"

    /** Not in the SDK either. */
    const val ACTION_WIFI_CALLING = "android.settings.WIFI_CALLING_SETTINGS"

    /** Pages of Android Settings the SDK does not list. */
    const val ACTION_LOCK_SCREEN = "android.settings.LOCK_SCREEN_SETTINGS"
    const val ACTION_DARK_THEME = "android.settings.DARK_THEME_SETTINGS"
    const val ACTION_SCREEN_TIMEOUT = "android.settings.SCREEN_TIMEOUT_SETTINGS"
    const val ACTION_SCANNING = "android.settings.LOCATION_SCANNING_SETTINGS"

    /** Android Settings marks the row with this key; the SDK does not list the extra. */
    private const val EXTRA_ROW = ":settings:fragment_args_key"

    /** The rows of USB and wireless debugging in the developer options. */
    const val ROW_USB = "enable_adb"
    const val ROW_WIFI = "toggle_adb_wireless"

    private val APP_PAGES = setOf(FixPage.APP_BATTERY, FixPage.APP_DATA, FixPage.APP_INFO)

    private fun packageUri(pkg: String) = Uri.fromParts("package", pkg, null)

    private fun intents(page: FixPage, pkg: String?): List<Intent> = when (page) {
        FixPage.APP_BATTERY -> listOfNotNull(pkg?.let { Intent(ACTION_APP_BATTERY, packageUri(it)) })
        FixPage.APP_DATA ->
            listOfNotNull(pkg?.let { Intent(Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS, packageUri(it)) })
        FixPage.APP_INFO -> listOfNotNull(pkg?.let { Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri(it)) })
        FixPage.WIFI_CALLING -> listOf(Intent(ACTION_WIFI_CALLING))
        FixPage.NETWORK -> listOf(Intent(Settings.ACTION_WIRELESS_SETTINGS), Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS))
    }

    /** [wanted] and what stands in for it, best first. */
    private fun chain(wanted: FixPage): List<FixPage> = when (wanted) {
        FixPage.APP_BATTERY, FixPage.APP_DATA -> listOf(wanted, FixPage.APP_INFO)
        FixPage.WIFI_CALLING -> listOf(wanted, FixPage.NETWORK)
        FixPage.APP_INFO, FixPage.NETWORK -> listOf(wanted)
    }

    private fun installed(context: Context, pkg: String) = try {
        context.packageManager.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    /** The page that opens for [wanted]: the next best where the phone lacks it, null for an app that is not installed. */
    fun page(context: Context, wanted: FixPage, pkg: String?): FixPage? {
        if (wanted in APP_PAGES && (pkg == null || !installed(context, pkg))) return null
        return chain(wanted).firstOrNull { page ->
            intents(page, pkg).any { it.resolveActivity(context.packageManager) != null }
        } ?: chain(wanted).last()
    }

    /** Opens [wanted] or the next best page; without any the settings open at their start, else nothing happens. */
    fun open(context: Context, wanted: FixPage, pkg: String?) {
        if (chain(wanted).any { page -> intents(page, pkg).any { start(context, it) } }) return
        start(context, Intent(Settings.ACTION_SETTINGS))
    }

    /** The page with the switch of a tip, else the general one it hangs under, else the start of the settings. */
    fun openTip(context: Context, kind: TipKind) {
        val pages = when (kind) {
            TipKind.ALWAYS_ON_DISPLAY -> listOf(ACTION_LOCK_SCREEN, Settings.ACTION_DISPLAY_SETTINGS)
            TipKind.REFRESH_RATE, TipKind.BRIGHTNESS -> listOf(Settings.ACTION_DISPLAY_SETTINGS)
            TipKind.DARK_THEME -> listOf(ACTION_DARK_THEME, Settings.ACTION_DISPLAY_SETTINGS)
            TipKind.SCREEN_TIMEOUT -> listOf(ACTION_SCREEN_TIMEOUT, Settings.ACTION_DISPLAY_SETTINGS)
            TipKind.WIFI_SCAN, TipKind.BLUETOOTH_SCAN ->
                listOf(ACTION_SCANNING, Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        }
        if (pages.none { start(context, Intent(it)) }) start(context, Intent(Settings.ACTION_SETTINGS))
    }

    /** The page where usage access is allowed. */
    fun openUsageAccess(context: Context) = openOrSettings(context, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))

    /** The page with the build number. */
    fun openAboutPhone(context: Context) = openOrSettings(context, Intent(Settings.ACTION_DEVICE_INFO_SETTINGS))

    /** The developer options, with [row] marked where the phone knows it. */
    fun openDeveloperOptions(context: Context, row: String? = null) {
        val page = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        row?.let { page.putExtra(EXTRA_ROW, it) }
        openOrSettings(context, page)
    }

    /** Opens Shizuku itself; false when it is not installed or does not start. */
    fun openShizuku(context: Context): Boolean {
        val app = context.packageManager.getLaunchIntentForPackage(AccessDetector.SHIZUKU_PACKAGE) ?: return false
        return start(context, app)
    }

    /** A phone may leave a page out: then the settings open at their start, and without those nothing happens. */
    private fun openOrSettings(context: Context, page: Intent) {
        if (!start(context, page)) start(context, Intent(Settings.ACTION_SETTINGS))
    }

    /** False when the phone has no such page or keeps it to itself. */
    private fun start(context: Context, page: Intent): Boolean = try {
        context.startActivity(page)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

/**
 * What the person hid or called fine among the findings. It only changes what the app shows and stays on the phone.
 *
 * A hidden finding (rule plus app) stays away until the phone comes off the charger again, also after a short charge
 * that lets Android's statistics go on: it keeps the id of the newest snapshot at that time. Ids follow the order in
 * which the snapshots were taken, so a clock that is set right cannot bring it back. It comes back earlier once it
 * is twice as bad as when it was hidden. Fine holds for good, for the app, or for the rule where a finding names no
 * app.
 */
class FindingMarks(context: Context) {
    /**
     * [hidden]: the id of the newest snapshot when the finding was hidden; [ratios]: its value by its threshold
     * then. [fine]: the ids of [fineId].
     */
    data class Marks(
        val hidden: Map<String, Long> = emptyMap(),
        val fine: Set<String> = emptySet(),
        val ratios: Map<String, Float> = emptyMap(),
    ) {
        /** True when the finding is not to be shown. */
        fun covers(kind: FindingKind, subject: String, periodRowId: Long, ratio: Double = 0.0): Boolean =
            isFine(kind, subject) || hides(kind, subject, periodRowId, ratio)

        fun isFine(kind: FindingKind, subject: String): Boolean = fineId(kind, subject) in fine

        /**
         * True while the finding stays hidden: [periodRowId] is the first snapshot since the last charge, [ratio]
         * how bad the finding is now. A finding hidden without a ratio stays until the charge.
         */
        fun hides(kind: FindingKind, subject: String, periodRowId: Long, ratio: Double): Boolean {
            val id = hiddenId(kind, subject)
            val at = hidden[id] ?: return false
            val then = ratios[id]
            return at >= periodRowId && (then == null || ratio.toFloat() < 2 * then)
        }
    }

    private val preferences = context.getSharedPreferences("findings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val marks: StateFlow<Marks> get() = state

    fun hide(kind: FindingKind, subject: String, newestRowId: Long, ratio: Double) = change {
        val id = hiddenId(kind, subject)
        putLong(HIDDEN + id, newestRowId)
        if (ratio > 0) putFloat(RATIO + id, ratio.toFloat()) else remove(RATIO + id)
    }

    fun unhide(kind: FindingKind, subject: String) = change {
        val id = hiddenId(kind, subject)
        remove(HIDDEN + id)
        remove(RATIO + id)
    }

    fun markFine(kind: FindingKind, subject: String) = change { putStringSet(FINE, state.value.fine + fineId(kind, subject)) }

    fun unmarkFine(id: String) = change { putStringSet(FINE, state.value.fine - id) }

    private fun change(edit: android.content.SharedPreferences.Editor.() -> Unit) {
        preferences.edit { edit() }
        state.value = read()
    }

    private fun read(): Marks {
        val all = preferences.all
        val hidden = all.entries.filter { it.key.startsWith(HIDDEN) }
            .mapNotNull { (key, value) -> (value as? Long)?.let { key.removePrefix(HIDDEN) to it } }
        val ratios = all.entries.filter { it.key.startsWith(RATIO) }
            .mapNotNull { (key, value) -> (value as? Float)?.let { key.removePrefix(RATIO) to it } }
        return Marks(hidden.toMap(), preferences.getStringSet(FINE, null).orEmpty().toSet(), ratios.toMap())
    }

    companion object {
        private const val HIDDEN = "hidden:"
        private const val RATIO = "ratio:"
        private const val FINE = "fine"
        private const val FINE_APP = "app:"
        private const val FINE_RULE = "rule:"

        private fun hiddenId(kind: FindingKind, subject: String) = "${kind.name}:$subject"

        /** The only rule about no app is the one about the mobile radio. */
        fun fineId(kind: FindingKind, subject: String): String =
            if (kind == FindingKind.MODEM_ACTIVE) FINE_RULE + kind.name else FINE_APP + subject

        /** The app of a fine id, or null when it names a rule. */
        fun appOf(id: String): String? = id.takeIf { it.startsWith(FINE_APP) }?.removePrefix(FINE_APP)

        fun ruleOf(id: String): FindingKind? =
            id.takeIf { it.startsWith(FINE_RULE) }?.removePrefix(FINE_RULE)?.let { name -> FindingKind.entries.firstOrNull { it.name == name } }
    }
}
