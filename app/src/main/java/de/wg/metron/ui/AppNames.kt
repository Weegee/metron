// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import android.content.pm.PackageManager
import de.wg.metron.R
import de.wg.metron.data.PackageMemory
import de.wg.metron.core.analysis.SYSTEM_PACKAGE
import de.wg.metron.store.KnownAppEntity

/** Why a row has the name it has; everything but [INSTALLED] is explained in the detail. */
enum class NameKind { INSTALLED, REMOVED, OTHER_PROFILE, SANDBOX, ISOLATED, UNKNOWN }

/** [packageName] is the package whose icon fits the row, if there is one. */
data class AppName(val name: String, val kind: NameKind = NameKind.INSTALLED, val packageName: String? = null)

/**
 * Names a row of the list: the installed app, else what Metron saw installed before ([known]), else what the number
 * of the UID says. Nothing is looked up outside the phone.
 */
class AppNames(
    context: Context,
    private val known: List<KnownAppEntity>,
    private val memory: PackageMemory = PackageMemory(context.applicationContext),
) {
    private val app = context.applicationContext
    private val pm = app.packageManager
    private val uninstalledKept by lazy {
        memory.of("uninstalled") {
            pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(PackageManager.MATCH_UNINSTALLED_PACKAGES.toLong()))
        }
    }

    /** [key] is the key of the row: a package name, "uid:N", or one of the two system keys. */
    fun of(key: String, packages: List<String>): AppName {
        if (key == SYSTEM_PACKAGE) return AppName(app.getString(R.string.export_part_android_system), packageName = key)
        if (key == "system") return AppName(app.getString(R.string.export_system_subject))
        val uid = key.removePrefix("uid:").takeIf { key.startsWith("uid:") }?.toIntOrNull()
        if (uid == null) return ofPackage(key)
        val appId = uid % PER_USER
        return when {
            uid >= PER_USER -> {
                // Metron sees only its own profile: an app missing here may well be installed there.
                val inner = packages.firstOrNull()
                AppName(
                    inner?.let { app.getString(R.string.app_other_profile, installedLabel(it) ?: seenLabel(it)) }
                        ?: app.getString(R.string.app_other_profile_unknown),
                    NameKind.OTHER_PROFILE, inner,
                )
            }
            appId in SANDBOX_UIDS -> {
                val owner = ofUid(appId - SANDBOX_OFFSET)
                AppName(
                    owner?.let { app.getString(R.string.app_sandbox, it.name) } ?: app.getString(R.string.app_sandbox_unknown),
                    NameKind.SANDBOX, owner?.packageName,
                )
            }
            appId in ISOLATED_UIDS -> AppName(app.getString(R.string.app_isolated), NameKind.ISOLATED)
            else -> packages.firstOrNull()?.let(::ofPackage) ?: ofUid(uid)
                ?: AppName(app.getString(R.string.app_unknown, uid.toString()), NameKind.UNKNOWN)
        }
    }

    private fun ofPackage(packageName: String): AppName {
        installedLabel(packageName)?.let { return AppName(it, packageName = packageName) }
        return removed(seenLabel(packageName), packageName)
    }

    /** The name of a package that is not installed in this profile. */
    private fun seenLabel(packageName: String): String =
        known.filter { it.packageName == packageName }.maxByOrNull { it.lastSeenMs }?.label
            ?: KnownApps.name(packageName) ?: packageName

    /** Own table first, then what the system still knows about the number. */
    private fun ofUid(uid: Int): AppName? {
        known.filter { it.uid == uid }.maxByOrNull { it.lastSeenMs }?.let {
            return installedLabel(it.packageName)?.let { label -> AppName(label, packageName = it.packageName) }
                ?: removed(it.label, it.packageName)
        }
        memory.of("uid:$uid") { pm.getPackagesForUid(uid)?.firstOrNull() }?.let { return ofPackage(it) }
        val kept = uninstalledKept.firstOrNull { it.uid == uid } ?: return null
        return removed(pm.getApplicationLabel(kept).toString(), kept.packageName)
    }

    private fun removed(label: String, packageName: String) =
        AppName(app.getString(R.string.app_removed, label), NameKind.REMOVED, packageName)

    private fun installedLabel(packageName: String): String? = memory.of("label:$packageName") {
        try {
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    private companion object {
        const val PER_USER = 100_000
        /** `Process.FIRST_SDK_SANDBOX_UID` to its last: the sandbox of the app with the UID 10000 below. */
        val SANDBOX_UIDS = 20_000..29_999
        const val SANDBOX_OFFSET = 10_000
        /** UIDs of isolated processes, those of app zygotes included. */
        val ISOLATED_UIDS = 90_000..99_999
    }
}
