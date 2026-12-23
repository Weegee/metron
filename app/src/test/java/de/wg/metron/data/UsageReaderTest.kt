// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import org.robolectric.shadows.ShadowTelephony.ShadowSms
import android.view.accessibility.AccessibilityManager
import android.telecom.TelecomManager
import android.provider.Settings
import android.app.admin.DevicePolicyManager
import android.accessibilityservice.AccessibilityServiceInfo
import de.wg.metron.ui.installApps
import android.provider.AlarmClock
import android.content.IntentFilter
import android.content.Intent
import android.content.ComponentName
import android.app.PendingIntent
import android.app.AlarmManager
import android.Manifest
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageInfo
import android.content.pm.ServiceInfo
import org.robolectric.util.ReflectionHelpers
import android.os.Process
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowUsageStatsManager

@RunWith(RobolectricTestRunner::class)
class UsageReaderTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun usageAccessMode(mode: Int) {
        val appOps = context.getSystemService(AppOpsManager::class.java)
        shadowOf(appOps).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName, mode)
    }

    private fun allowUsageAccess() = usageAccessMode(AppOpsManager.MODE_ALLOWED)

    private fun event(type: Int, pkg: String, cls: String, time: Long) =
        ShadowUsageStatsManager.EventBuilder.buildEvent()
            .setEventType(type).setPackage(pkg).setClass(cls).setTimeStamp(time).build()

    @Test
    fun withoutUsageAccessItIsNull() {
        usageAccessMode(AppOpsManager.MODE_IGNORED)
        assertNull(UsageReader(context).appUsage(0, 1000))
        assertNull(NetworkReader(context).traffic(0, 1000))
    }

    @Test
    fun defaultModeFollowsThePermission() {
        usageAccessMode(AppOpsManager.MODE_DEFAULT)
        shadowOf(context as android.app.Application).denyPermissions(android.Manifest.permission.PACKAGE_USAGE_STATS)
        assertNull(UsageReader(context).appUsage(0, 1000))
        shadowOf(context as android.app.Application).grantPermissions(android.Manifest.permission.PACKAGE_USAGE_STATS)
        assertEquals(true, UsageReader(context).appUsage(0, 1000) != null)
    }

    @Test
    fun foregroundServiceTimeAddsUpStartsAndStops() {
        allowUsageAccess()
        val manager = shadowOf(context.getSystemService(UsageStatsManager::class.java))
        val start = UsageEvents.Event.FOREGROUND_SERVICE_START
        val stop = UsageEvents.Event.FOREGROUND_SERVICE_STOP
        // org.example.player: 1 000 to 4 000 and 6 000 to 7 000 = 4 000 ms.
        manager.addEvent(event(start, "org.example.player", "Svc", 1_000))
        manager.addEvent(event(stop, "org.example.player", "Svc", 4_000))
        manager.addEvent(event(start, "org.example.player", "Svc", 6_000))
        manager.addEvent(event(stop, "org.example.player", "Svc", 7_000))
        // org.example.sync: started at 8 000 and still running at 10 000 = 2 000 ms.
        manager.addEvent(event(start, "org.example.sync", "Svc", 8_000))
        val usage = UsageReader(context).appUsage(0, 10_000)!!.associateBy { it.packageName }
        assertEquals(4_000L, usage["org.example.player"]!!.foregroundServiceMs)
        assertEquals(2_000L, usage["org.example.sync"]!!.foregroundServiceMs)
    }

    private fun resumed(pkg: String, time: Long, cls: String = "Main") =
        event(UsageEvents.Event.ACTIVITY_RESUMED, pkg, cls, time)

    private fun paused(pkg: String, time: Long, cls: String = "Main") = event(UsageEvents.Event.ACTIVITY_PAUSED, pkg, cls, time)

    private fun onScreen(from: Long, to: Long, pkg: String) =
        UsageReader(context).appUsage(from, to)!!.firstOrNull { it.packageName == pkg }?.foregroundMs ?: 0L

    /** Two slices must add up to the whole range, however often a snapshot is taken. */
    @Test
    fun timeOnScreenIsClippedToTheSlice() {
        allowUsageAccess()
        val manager = shadowOf(context.getSystemService(UsageStatsManager::class.java))
        manager.addEvent(resumed("org.example.reader", 10_000))
        manager.addEvent(paused("org.example.reader", 70_000))
        manager.addEvent(event(UsageEvents.Event.ACTIVITY_STOPPED, "org.example.reader", "Main", 71_000))
        assertEquals(30_000L, onScreen(0, 40_000, "org.example.reader"))
        assertEquals(30_000L, onScreen(40_000, 100_000, "org.example.reader"))
        assertEquals(60_000L, onScreen(0, 100_000, "org.example.reader"))
        assertEquals(0L, onScreen(80_000, 100_000, "org.example.reader"))
    }

    @Test
    fun anAppOpenSinceBeforeTheSliceCountsFromItsStart() {
        allowUsageAccess()
        val manager = shadowOf(context.getSystemService(UsageStatsManager::class.java))
        manager.addEvent(resumed("org.example.video", 1_000))
        assertEquals(20_000L, onScreen(50_000, 70_000, "org.example.video"))
    }

    @Test
    fun screenOffAndShutdownEndTheTimeOnScreen() {
        allowUsageAccess()
        val manager = shadowOf(context.getSystemService(UsageStatsManager::class.java))
        manager.addEvent(resumed("org.example.maps", 1_000))
        manager.addEvent(event(UsageEvents.Event.SCREEN_NON_INTERACTIVE, "android", "", 4_000))
        manager.addEvent(resumed("org.example.mail", 6_000))
        manager.addEvent(event(UsageEvents.Event.DEVICE_SHUTDOWN, "android", "", 8_000))
        assertEquals(3_000L, onScreen(0, 100_000, "org.example.maps"))
        assertEquals(2_000L, onScreen(0, 100_000, "org.example.mail"))
    }

    @Test
    fun twoActivitiesOfOneAppCountOnce() {
        allowUsageAccess()
        val manager = shadowOf(context.getSystemService(UsageStatsManager::class.java))
        manager.addEvent(resumed("org.example.shop", 1_000, "List"))
        manager.addEvent(resumed("org.example.shop", 2_000, "Detail"))
        manager.addEvent(paused("org.example.shop", 3_000, "List"))
        manager.addEvent(paused("org.example.shop", 5_000, "Detail"))
        assertEquals(4_000L, onScreen(0, 10_000, "org.example.shop"))
    }

    @Test
    fun aServiceStartedBeforeTheSliceCountsInTheSlice() {
        allowUsageAccess()
        val manager = shadowOf(context.getSystemService(UsageStatsManager::class.java))
        manager.addEvent(event(UsageEvents.Event.FOREGROUND_SERVICE_START, "org.example.player", "Svc", 1_000))
        manager.addEvent(event(UsageEvents.Event.FOREGROUND_SERVICE_STOP, "org.example.player", "Svc", 9_000))
        val usage = UsageReader(context).appUsage(5_000, 20_000)!!.single()
        assertEquals(4_000L, usage.foregroundServiceMs)
    }

    private fun service(type: Int, pkg: String, time: Long) = event(type, pkg, "Svc", time)

    @Test
    fun servicesSayWhetherTheyRunOrWhenTheyEnded() {
        allowUsageAccess()
        val manager = shadowOf(context.getSystemService(UsageStatsManager::class.java))
        manager.addEvent(service(UsageEvents.Event.FOREGROUND_SERVICE_START, "org.example.ended", 1_000))
        manager.addEvent(service(UsageEvents.Event.FOREGROUND_SERVICE_START, "org.example.running", 2_000))
        manager.addEvent(service(UsageEvents.Event.FOREGROUND_SERVICE_STOP, "org.example.ended", 3_000))
        val states = AndroidLiveReader(context).services(0, 10_000)!!
        assertEquals(ServiceState.Ended(3_000, 2_000), states["org.example.ended"])
        assertEquals(ServiceState.Running(2_000, 8_000), states["org.example.running"])
        assertNull(states["org.example.other"])
    }

    @Test
    fun aShutdownEndsEveryService() {
        allowUsageAccess()
        val manager = shadowOf(context.getSystemService(UsageStatsManager::class.java))
        manager.addEvent(service(UsageEvents.Event.FOREGROUND_SERVICE_START, "org.example.music", 1_000))
        manager.addEvent(event(UsageEvents.Event.DEVICE_SHUTDOWN, "android", "", 5_000))
        assertEquals(ServiceState.Ended(5_000, 4_000), AndroidLiveReader(context).services(0, 10_000)!!["org.example.music"])
    }

    private val day = 24L * 60 * 60 * 1000

    /** A VPN that has run for days must not vanish: services are looked for a week back, the screen for a day. */
    @Test
    fun aServiceStartedDaysBeforeTheRangeStillRuns() {
        allowUsageAccess()
        val manager = shadowOf(context.getSystemService(UsageStatsManager::class.java))
        manager.addEvent(service(UsageEvents.Event.FOREGROUND_SERVICE_START, "org.example.vpn", 10 * day))
        manager.addEvent(resumed("org.example.video", 10 * day))
        val from = 13 * day
        val reader = UsageReader(context)
        val walk = reader.walk(from, from + 60_000)!!
        assertEquals(Spans(60_000, 10 * day, null), walk.services["org.example.vpn"])
        assertNull(walk.onScreen["org.example.video"])
        // The second read remembers the start, and still sees what came since.
        manager.addEvent(service(UsageEvents.Event.FOREGROUND_SERVICE_STOP, "org.example.vpn", from + 90_000))
        assertEquals(Spans(90_000, null, from + 90_000), reader.walk(from, from + 120_000)!!.services["org.example.vpn"])
        // More than a week before the range nothing is looked for.
        assertNull(UsageReader(context).walk(18 * day, 18 * day + 60_000)!!.services["org.example.other"])
    }

    @Test
    fun aRestartBeforeTheDayOfTheRangeEndsAnOldService() {
        allowUsageAccess()
        val manager = shadowOf(context.getSystemService(UsageStatsManager::class.java))
        manager.addEvent(service(UsageEvents.Event.FOREGROUND_SERVICE_START, "org.example.vpn", 10 * day))
        manager.addEvent(event(UsageEvents.Event.DEVICE_SHUTDOWN, "android", "", 11 * day))
        assertEquals(0L, UsageReader(context).walk(13 * day, 13 * day + 60_000)!!.services.getValue("org.example.vpn").totalMs)
        assertNull(UsageReader(context).walk(13 * day, 13 * day + 60_000)!!.services.getValue("org.example.vpn").openSinceMs)
    }

    /** Android 14 has no event filter: the same events come out of the whole stream. */
    @Test
    @Config(sdk = [34])
    fun anOldServiceIsAlsoFoundOnAndroid14() {
        allowUsageAccess()
        val manager = shadowOf(context.getSystemService(UsageStatsManager::class.java))
        manager.addEvent(service(UsageEvents.Event.FOREGROUND_SERVICE_START, "org.example.vpn", 10 * day))
        assertEquals(Spans(60_000, 10 * day, null), UsageReader(context).walk(13 * day, 13 * day + 60_000)!!.services["org.example.vpn"])
    }

    @Test
    fun afterTheClockWasSetTheOldEventsAreReadAgain() {
        allowUsageAccess()
        val manager = shadowOf(context.getSystemService(UsageStatsManager::class.java))
        var boot = 1_000_000L
        val reader = UsageReader(context, bootClockMs = { boot })
        val from = 13 * day
        assertNull(reader.walk(from, from + 60_000)!!.services["org.example.vpn"])
        // As if Android had moved its history: an event now lies where nothing was before.
        manager.addEvent(service(UsageEvents.Event.FOREGROUND_SERVICE_START, "org.example.vpn", 10 * day))
        assertNull(reader.walk(from, from + 60_000)!!.services["org.example.vpn"])
        boot += 3_600_000
        assertEquals(10 * day, reader.walk(from, from + 60_000)!!.services.getValue("org.example.vpn").openSinceMs)
    }

    private val file = File(context.cacheDir, "services-before-test.txt").also { it.delete() }

    /** Each background run may be a new process: what is kept on disk gives the same as reading all again. */
    @Test
    fun aNewProcessKnowsTheServicesFromTheFile() {
        allowUsageAccess()
        val manager = shadowOf(context.getSystemService(UsageStatsManager::class.java))
        manager.addEvent(service(UsageEvents.Event.FOREGROUND_SERVICE_START, "org.example.vpn", 10 * day))
        manager.addEvent(service(UsageEvents.Event.FOREGROUND_SERVICE_START, "org.example.music", 11 * day))
        manager.addEvent(service(UsageEvents.Event.FOREGROUND_SERVICE_STOP, "org.example.music", 11 * day + 1_000))
        fun reader() = UsageReader(context, file) { 0 }
        // Runs of half an hour over three days, each in a new process.
        for (i in 0 until 3 * 48) {
            val from = 13 * day + i * day / 48
            val to = from + day / 48
            manager.addEvent(service(UsageEvents.Event.FOREGROUND_SERVICE_START, "org.example.sync", from + 1_000))
            manager.addEvent(service(UsageEvents.Event.FOREGROUND_SERVICE_STOP, "org.example.sync", from + 61_000))
            val all = UsageReader(context, null) { 0 }.walk(from, to)!!
            val kept = reader().walk(from, to)!!
            assertEquals("run $i", all.services, kept.services)
            assertEquals("run $i", all.onScreen, kept.onScreen)
            assertEquals(Spans(day / 48, 10 * day, null), kept.services["org.example.vpn"])
        }
        assertTrue(file.readText().endsWith("end"))
        // Few lines, however many events there were.
        assertTrue(file.readLines().size < 12)
    }

    @Test
    fun aHalfWrittenOrForeignFileIsReadAgain() {
        allowUsageAccess()
        val manager = shadowOf(context.getSystemService(UsageStatsManager::class.java))
        manager.addEvent(service(UsageEvents.Event.FOREGROUND_SERVICE_START, "org.example.vpn", 10 * day))
        for (text in listOf("", "1\t0\t${12 * day}\t0\n19\t5", "9\t0\t${12 * day}\t0\nend", "nonsense")) {
            file.writeText(text)
            assertEquals(text, Spans(60_000, 10 * day, null),
                UsageReader(context, file) { 0 }.walk(13 * day, 13 * day + 60_000)!!.services["org.example.vpn"])
        }
    }

    @Test
    fun theFileGoesWithTheAccess() {
        allowUsageAccess()
        UsageReader(context, file) { 0 }.walk(13 * day, 13 * day + 60_000)
        assertTrue(file.exists())
        usageAccessMode(AppOpsManager.MODE_IGNORED)
        assertNull(UsageReader(context, file) { 0 }.walk(13 * day, 13 * day + 60_000))
        assertFalse(file.exists())
    }

    @Test
    fun servicesAloneAreTheSameAsInTheWholeWalk() {
        allowUsageAccess()
        val manager = shadowOf(context.getSystemService(UsageStatsManager::class.java))
        manager.addEvent(service(UsageEvents.Event.FOREGROUND_SERVICE_START, "org.example.vpn", 10 * day))
        manager.addEvent(resumed("org.example.video", 13 * day + 1_000))
        val from = 13 * day
        assertEquals(UsageReader(context).walk(from, from + 60_000)!!.services, UsageReader(context).services(from, from + 60_000))
    }

    @Test
    fun anAppWithAVpnServiceIsKnown() {
        val packages = shadowOf(context.packageManager)
        for ((name, permission) in listOf("org.example.vpn" to Manifest.permission.BIND_VPN_SERVICE, "org.example.music" to null)) {
            packages.installPackage(PackageInfo().apply {
                packageName = name
                services = arrayOf(ServiceInfo().also {
                    it.packageName = name
                    it.name = "$name.Service"
                    it.permission = permission
                })
            })
        }
        val reader = AndroidLiveReader(context)
        assertTrue(reader.isVpnApp("org.example.vpn"))
        assertFalse(reader.isVpnApp("org.example.music"))
        assertFalse(reader.isVpnApp("org.example.gone"))
    }

    /** A restricted app's alarms do not fire. */
    @Test
    fun appsThatSetAlarmsAreNeeded() {
        val packages = shadowOf(context.packageManager)
        installApps(context, "org.example.clock", "org.example.sleep", "org.example.music")
        val setAlarm = ComponentName("org.example.clock", "org.example.clock.SetAlarm")
        packages.addActivityIfNotPresent(setAlarm)
        packages.addIntentFilterForActivity(setAlarm, IntentFilter(AlarmClock.ACTION_SET_ALARM).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
        })
        packages.installPackage(PackageInfo().apply {
            packageName = "org.example.calendar"
            requestedPermissions = arrayOf(Manifest.permission.USE_EXACT_ALARM)
        })
        val reader = AndroidLiveReader(context)
        assertTrue(reader.isNeeded("org.example.clock"))
        assertTrue(reader.isNeeded("org.example.calendar"))
        assertFalse(reader.isNeeded("org.example.sleep"))
        assertFalse(reader.isNeeded("org.example.music"))
        assertFalse(reader.isNeeded("org.example.gone"))

        // The app that set the next alarm clock, whatever it declares; the answer is not kept.
        val show = PendingIntent.getActivity(context, 0, Intent(), PendingIntent.FLAG_IMMUTABLE)
        shadowOf(show).setCreatorPackage("org.example.sleep")
        context.getSystemService(AlarmManager::class.java).setAlarmClock(AlarmManager.AlarmClockInfo(1_000_000, show), show)
        assertTrue(reader.isNeeded("org.example.sleep"))
        assertTrue(reader.isProtected("org.example.sleep", "de.wg.metron"))
        assertFalse(reader.isNeeded("org.example.music"))
    }

    /** Without them other apps get no messages. */
    @Test
    fun appsThatDeliverMessagesAreNeeded() {
        val packages = shadowOf(context.packageManager)
        installApps(context, "com.google.android.gms", "org.example.push", "org.example.chat", "org.example.own")
        val register = ComponentName("org.example.push", "org.example.push.Register")
        packages.addOrUpdateReceiver(ActivityInfo().apply {
            packageName = "org.example.push"
            name = "org.example.push.Register"
            exported = true
        })
        packages.addIntentFilterForReceiver(register, IntentFilter("org.unifiedpush.android.distributor.REGISTER"))
        val own = ComponentName("org.example.own", "org.example.own.Register")
        packages.addReceiverIfNotPresent(own)
        packages.addIntentFilterForReceiver(own, IntentFilter("org.unifiedpush.android.distributor.REGISTER"))
        val reader = AndroidLiveReader(context)
        assertTrue(reader.isNeeded("com.google.android.gms"))
        assertTrue(reader.isNeeded("org.example.push"))
        assertTrue(reader.isProtected("org.example.push", "de.wg.metron"))
        assertFalse(reader.isNeeded("org.example.chat"))
        assertFalse(reader.isNeeded("org.example.own"))
    }

    /** Restricting one of these would cost more than battery. */
    @Test
    fun appsInUseAreNeeded() {
        val reader = AndroidLiveReader(context)
        fun check(name: String, start: () -> Unit) {
            assertFalse(name, reader.isNeeded("org.example.$name"))
            start()
            assertTrue(name, reader.isNeeded("org.example.$name"))
        }
        val secure = context.contentResolver
        check("keyboard") { Settings.Secure.putString(secure, Settings.Secure.DEFAULT_INPUT_METHOD, "org.example.keyboard/.Keys") }
        check("watch") { Settings.Secure.putString(secure, "enabled_notification_listeners", "org.example.watch/.Listener") }
        check("dialer") { shadowOf(context.getSystemService(TelecomManager::class.java)).setDefaultDialerPackage("org.example.dialer") }
        check("sms") { ShadowSms.setDefaultSmsPackage("org.example.sms") }
        check("admin") {
            shadowOf(context.getSystemService(DevicePolicyManager::class.java))
                .setActiveAdmin(ComponentName("org.example.admin", "org.example.admin.Receiver"))
        }
        check("reader") {
            val service = AccessibilityServiceInfo()
            ReflectionHelpers.setField(service, "mComponentName", ComponentName("org.example.reader", "org.example.reader.Service"))
            shadowOf(context.getSystemService(AccessibilityManager::class.java)).setEnabledAccessibilityServiceList(listOf(service))
        }
        check("home") {
            val home = ComponentName("org.example.home", "org.example.home.Start")
            shadowOf(context.packageManager).addActivityIfNotPresent(home)
            shadowOf(context.packageManager).addIntentFilterForActivity(home, IntentFilter(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addCategory(Intent.CATEGORY_DEFAULT)
            })
        }
    }

    @Test
    fun metronShizukuAndroidAndVpnAppsAreProtected() {
        val reader = object : LiveReader {
            override fun services(fromMs: Long, toMs: Long): Map<String, ServiceState>? = null
            override fun backgroundRestricted(packageName: String): Boolean? = null
            override fun isVpnApp(packageName: String) = packageName == "org.example.vpn"
        }
        val own = "de.wg.metron"
        for (pkg in listOf(own, "moe.shizuku.privileged.api", "android", "org.example.vpn")) {
            assertTrue(pkg, reader.isProtected(pkg, own))
        }
        assertFalse(reader.isProtected("org.example.music", own))
    }
}
