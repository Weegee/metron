// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.AlarmClock
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationManagerCompat
import de.wg.metron.core.analysis.SYSTEM_PACKAGE
import org.xmlpull.v1.XmlPullParser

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

    /** An app that came with Android: the person cannot uninstall it or change its battery optimisation. */
    fun isSystemApp(packageName: String): Boolean = true

    /** True for an app with an icon to open it. */
    fun hasLauncherIcon(packageName: String): Boolean = false

    /** When the app was first installed on this phone; 0 when that cannot be told. */
    fun installedMs(packageName: String): Long = 0

    /** True when the app is exempt from battery optimisation, null when that cannot be told. */
    fun batteryExempt(packageName: String): Boolean? = null

    /** The apps that were on screen since [sinceMs], also while charging; empty when that cannot be told. */
    fun shownSince(sinceMs: Long): Set<String> = emptySet()

    /** True for an app that offers a VPN: its service runs for as long as the VPN is connected. */
    fun isVpnApp(packageName: String): Boolean = false

    /**
     * The apps the person leans on right now: phone, SMS, home screen and keyboard, device admins, accessibility
     * services, apps that may read the notifications (a watch gets its messages from one), and who set the next alarm.
     */
    fun inUse(): Set<String> = emptySet()

    /**
     * True for an alarm clock or calendar app: its alarms do not fire while it is restricted
     * (https://developer.android.com/topic/performance/background-optimization).
     */
    fun setsAlarms(packageName: String): Boolean = false

    /** True for an app that brings other apps their messages: without it those stay silent too. */
    fun deliversMessages(packageName: String): Boolean = false

    /** True for an app that has to keep running. Whoever asks about many apps asks [inUse] once. */
    fun isNeeded(packageName: String, inUse: Set<String> = inUse()): Boolean =
        packageName in inUse || setsAlarms(packageName) || deliversMessages(packageName)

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
        usage.services(fromMs, toMs)?.mapNotNull { (pkg, spans) ->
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

    override fun isSystemApp(packageName: String): Boolean = try {
        val info = app.packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
        info.flags and ApplicationInfo.FLAG_SYSTEM != 0
    } catch (_: PackageManager.NameNotFoundException) {
        true
    }

    override fun hasLauncherIcon(packageName: String): Boolean = app.packageManager.getLaunchIntentForPackage(packageName) != null

    override fun installedMs(packageName: String): Long = try {
        app.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0)).firstInstallTime
    } catch (_: PackageManager.NameNotFoundException) {
        0
    }

    override fun batteryExempt(packageName: String): Boolean? =
        app.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(packageName)

    // Without usage access Android gives nothing, and the daily values decide alone.
    override fun shownSince(sinceMs: Long): Set<String> = runCatching {
        app.getSystemService(UsageStatsManager::class.java)
            .queryAndAggregateUsageStats(sinceMs, System.currentTimeMillis())
            .filterValues { it.lastTimeVisible >= sinceMs }.keys.toSet()
    }.getOrDefault(emptySet())

    override fun isVpnApp(packageName: String): Boolean = try {
        val flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_SERVICES.toLong())
        app.packageManager.getPackageInfo(packageName, flags).services.orEmpty()
            .any { it.permission == Manifest.permission.BIND_VPN_SERVICE }
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    // What an app declares, kept until a package changes; what is in use now is asked again every time.
    private val declared = PackageMemory(app)

    // Each query on its own: a tablet has no phone or SMS app.
    override fun inUse(): Set<String> = listOf<() -> List<String?>>(
        { listOf(app.getSystemService(TelecomManager::class.java)?.defaultDialerPackage) },
        { listOf(Telephony.Sms.getDefaultSmsPackage(app)) },
        { app.getSystemService(DevicePolicyManager::class.java)?.activeAdmins.orEmpty().map { it.packageName } },
        // The next alarm clock names no app itself; the app behind the screen that shows it set it.
        { listOf(app.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.showIntent?.creatorPackage) },
        { NotificationManagerCompat.getEnabledListenerPackages(app).toList() },
        {
            app.getSystemService(AccessibilityManager::class.java)
                ?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).orEmpty()
                .map { service -> service.id?.let(ComponentName::unflattenFromString)?.packageName }
        },
        {
            val keyboard = Settings.Secure.getString(app.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            listOf(keyboard?.let(ComponentName::unflattenFromString)?.packageName)
        },
        {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val flags = PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            listOf(app.packageManager.resolveActivity(home, flags)?.activityInfo?.packageName)
        },
    ).flatMap { ask -> runCatching(ask).getOrDefault(emptyList()) }.filterNotNull().toSet()

    /**
     * An app that takes over "set an alarm", or that asks for USE_EXACT_ALARM. Android reserves that permission for
     * apps whose core function needs exact alarms, and names alarm clock and calendar apps
     * (https://developer.android.com/reference/android/Manifest.permission#USE_EXACT_ALARM,
     * https://developer.android.com/about/versions/14/changes/schedule-exact-alarms).
     * A query that fails is not kept and is asked again.
     */
    override fun setsAlarms(packageName: String): Boolean {
        val handles = runCatching {
            declared.refresh()
            declared.of("set:$packageName") {
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).setPackage(packageName)
                app.packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0)).isNotEmpty()
            }
        }.getOrDefault(false)
        return handles || runCatching {
            declared.of("exact:$packageName") {
                val flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong())
                app.packageManager.getPackageInfo(packageName, flags).requestedPermissions.orEmpty()
                    .contains(Manifest.permission.USE_EXACT_ALARM)
            }
        }.getOrDefault(false)
    }

    /**
     * Google Play services, or microG in its place, and every distributor of UnifiedPush: each has to offer a receiver
     * for this action (https://unifiedpush.org/developers/spec/android/). Where Google Play services are an ordinary
     * app, as on GrapheneOS, nothing else marks them as needed.
     */
    override fun deliversMessages(packageName: String): Boolean = packageName in GOOGLE_PUSH || runCatching {
        declared.refresh()
        declared.of("push:$packageName") {
            val intent = Intent(UNIFIED_PUSH_REGISTER).setPackage(packageName)
            app.packageManager.queryBroadcastReceivers(intent, PackageManager.ResolveInfoFlags.of(0))
                // The library that apps embed declares its receiver for the app's own use.
                .any { it.activityInfo.exported }
        }
    }.getOrDefault(false)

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

        /** Google Play services and the part older apps still ask for their messages; microG bears the same names. */
        private val GOOGLE_PUSH = setOf("com.google.android.gms", "com.google.android.gsf")
        private const val UNIFIED_PUSH_REGISTER = "org.unifiedpush.android.distributor.REGISTER"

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
