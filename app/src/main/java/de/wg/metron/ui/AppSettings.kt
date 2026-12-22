// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.content.edit
import androidx.core.net.toUri
import de.wg.metron.core.analysis.FindingKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Which page of the system settings the button in the app detail opens. */
enum class SettingsTarget { BATTERY, APP_INFO, NONE }

/** The settings page of one app: its battery page where the phone has one, else the app info. */
object AppSettings {
    /** Android Settings opens the battery page of one app with this action; the SDK does not list it. */
    const val ACTION_APP_BATTERY = "android.settings.VIEW_ADVANCED_POWER_USAGE_DETAIL"

    private fun battery(pkg: String) = Intent(ACTION_APP_BATTERY, "package:$pkg".toUri())
    private fun appInfo(pkg: String) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$pkg".toUri())

    /** NONE for an app that is not installed. */
    fun target(context: Context, pkg: String): SettingsTarget = try {
        context.packageManager.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
        if (battery(pkg).resolveActivity(context.packageManager) != null) SettingsTarget.BATTERY else SettingsTarget.APP_INFO
    } catch (_: PackageManager.NameNotFoundException) {
        SettingsTarget.NONE
    }

    fun open(context: Context, pkg: String) {
        if (target(context, pkg) == SettingsTarget.BATTERY && start(context, battery(pkg))) return
        openOrSettings(context, appInfo(pkg))
    }

    /** The page where usage access is allowed. */
    fun openUsageAccess(context: Context) = openOrSettings(context, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))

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
