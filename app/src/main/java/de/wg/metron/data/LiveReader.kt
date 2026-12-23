// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import org.xmlpull.v1.XmlPullParser
import android.os.BatteryManager
import android.os.Build
import android.content.res.Resources
import android.content.pm.ApplicationInfo
import android.Manifest
import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.provider.Telephony
import android.telecom.TelecomManager
import de.wg.metron.core.analysis.SYSTEM_PACKAGE
import android.content.Context
import android.content.pm.PackageManager

/**
 * Whether an app's foreground service runs right now, or when the last one ended. Start, end and [totalMs], the
 * time it ran in the asked range, come from the same usage events.
 */
sealed interface ServiceState {
    val totalMs: Long

    data class Running(val sinceMs: Long, override val totalMs: Long) : ServiceState
    data class Ended(val atMs: Long, override val totalMs: Long) : ServiceState
}

/** Facts that are read again with every refresh and never stored: what is true now, not what happened. */
interface LiveReader {
    /** Per package; a package without events is absent, which means unknown. null without usage access. */
    fun services(fromMs: Long, toMs: Long): Map<String, ServiceState>?

    /** True when background use of the app is restricted, null when that cannot be told. */
    fun backgroundRestricted(packageName: String): Boolean?

    /** An app with a system image and no launcher icon: part of Android, not something a person opens. */
    fun isAndroidService(packageName: String): Boolean = false

    /** True for an app that offers a VPN: its service runs for as long as the VPN is connected. */
    fun isVpnApp(packageName: String): Boolean = false

    /** True for the phone and SMS app in use and for device admins: Android keeps these running itself. */
    fun isNeeded(packageName: String): Boolean = false

    /** The state of health the battery itself reports, in percent; null when the phone gives none. */
    fun stateOfHealth(): Int? = null

    /** The capacity the maker built the battery for, in mAh; null when the phone does not name it. */
    fun designCapacityMah(): Int? = null

    /** The capacity when new of this model in the list Metron carries, in mAh; null when the model is not in it. */
    fun listedCapacityMah(): Int? = null

    object None : LiveReader {
        override fun services(fromMs: Long, toMs: Long): Map<String, ServiceState>? = null
        override fun backgroundRestricted(packageName: String): Boolean? = null
    }
}

/** Apps Metron never offers to restrict: itself, Shizuku, VPN apps, parts of Android and what [LiveReader.isNeeded] names. */
fun LiveReader.isProtected(packageName: String, own: String): Boolean =
    packageName == own || packageName == AccessDetector.SHIZUKU_PACKAGE || packageName == SYSTEM_PACKAGE ||
        isVpnApp(packageName) || isAndroidService(packageName) || isNeeded(packageName)

class AndroidLiveReader(context: Context) : LiveReader {
    private val app = context.applicationContext
    private val usage = UsageReader(app)

    override fun services(fromMs: Long, toMs: Long): Map<String, ServiceState>? =
        usage.walk(fromMs, toMs)?.services?.mapNotNull { (pkg, spans) ->
            val state = spans.openSinceMs?.let { ServiceState.Running(it, spans.totalMs) }
                ?: spans.lastEndMs?.let { ServiceState.Ended(it, spans.totalMs) }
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

    override fun isAndroidService(packageName: String): Boolean = try {
        val info = app.packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
        val system = info.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        system && app.packageManager.getLaunchIntentForPackage(packageName) == null
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    override fun isVpnApp(packageName: String): Boolean = try {
        val flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_SERVICES.toLong())
        app.packageManager.getPackageInfo(packageName, flags).services.orEmpty()
            .any { it.permission == Manifest.permission.BIND_VPN_SERVICE }
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    // Each query on its own: a tablet has no phone or SMS app.
    override fun isNeeded(packageName: String): Boolean =
        runCatching { app.getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull() == packageName ||
            runCatching { Telephony.Sms.getDefaultSmsPackage(app) }.getOrNull() == packageName ||
            runCatching { app.getSystemService(DevicePolicyManager::class.java)?.activeAdmins }.getOrNull()
                .orEmpty().any { it.packageName == packageName }

    override fun stateOfHealth(): Int? = try {
        app.getSystemService(BatteryManager::class.java)?.getIntProperty(PROPERTY_STATE_OF_HEALTH)?.takeIf { it in 1..120 }
    } catch (_: Exception) {
        // Hidden property behind BATTERY_STATS: a refusal or an unknown number means "not reported".
        null
    }

    private val listed by lazy { CapacityList.of(app, Build.DEVICE, Build.MODEL) }

    override fun listedCapacityMah(): Int? = listed

    // The maker's power profile is part of the framework resources; it has no public reader.
    @SuppressLint("DiscouragedApi")
    override fun designCapacityMah(): Int? = try {
        val system = Resources.getSystem()
        val id = system.getIdentifier("power_profile", "xml", "android")
        if (id == 0) null else system.getXml(id).use(::designCapacity)
    } catch (_: Exception) {
        null
    }

    companion object {
        /** BatteryManager.BATTERY_PROPERTY_STATE_OF_HEALTH, which the SDK does not list. */
        const val PROPERTY_STATE_OF_HEALTH = 10

        /** The item `battery.capacity` of a power profile; a value up to 1000 mAh is a placeholder, not a phone. */
        fun designCapacity(xml: XmlPullParser): Int? {
            var event = xml.next()
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && xml.name == "item" && xml.getAttributeValue(null, "name") == "battery.capacity") {
                    return xml.nextText().trim().toDoubleOrNull()?.toInt()?.takeIf { it > 1000 }
                }
                event = xml.next()
            }
            return null
        }

        /** AppOpsManager.OPSTR_RUN_ANY_IN_BACKGROUND, which the SDK does not list. */
        const val OP_RUN_ANY_IN_BACKGROUND = "android:run_any_in_background"
    }
}
