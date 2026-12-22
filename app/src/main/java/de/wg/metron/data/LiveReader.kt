// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.app.AppOpsManager
import android.content.Context
import android.content.pm.PackageManager

/** Whether an app's foreground service runs right now, or when the last one ended. */
sealed interface ServiceState {
    data class Running(val sinceMs: Long) : ServiceState
    data class Ended(val atMs: Long) : ServiceState
}

/** Facts that are read again with every refresh and never stored: what is true now, not what happened. */
interface LiveReader {
    /** Per package; a package without events is absent, which means unknown. null without usage access. */
    fun services(fromMs: Long, toMs: Long): Map<String, ServiceState>?

    /** True when background use of the app is restricted, null when that cannot be told. */
    fun backgroundRestricted(packageName: String): Boolean?

    object None : LiveReader {
        override fun services(fromMs: Long, toMs: Long): Map<String, ServiceState>? = null
        override fun backgroundRestricted(packageName: String): Boolean? = null
    }
}

class AndroidLiveReader(context: Context) : LiveReader {
    private val app = context.applicationContext
    private val usage = UsageReader(app)

    override fun services(fromMs: Long, toMs: Long): Map<String, ServiceState>? =
        usage.walk(fromMs, toMs)?.services?.mapNotNull { (pkg, spans) ->
            val state = spans.openSinceMs?.let { ServiceState.Running(it) } ?: spans.lastEndMs?.let { ServiceState.Ended(it) }
            state?.let { pkg to it }
        }?.toMap()

    override fun backgroundRestricted(packageName: String): Boolean? = try {
        val uid = app.packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0)).uid
        val mode = app.getSystemService(AppOpsManager::class.java).unsafeCheckOpNoThrow(OP_RUN_ANY_IN_BACKGROUND, uid, packageName)
        when (mode) {
            AppOpsManager.MODE_IGNORED -> true
            AppOpsManager.MODE_ALLOWED -> false
            else -> null
        }
    } catch (_: Exception) {
        // The op is not part of the public API: whatever goes wrong means "unknown", and nothing is shown.
        null
    }

    companion object {
        /** AppOpsManager.OPSTR_RUN_ANY_IN_BACKGROUND, which the SDK does not list. */
        const val OP_RUN_ANY_IN_BACKGROUND = "android:run_any_in_background"
    }
}
