// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.store.KnownAppEntity
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class AppNamesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val names = AppNames(
        context,
        listOf(
            KnownAppEntity(10105, "org.example.gone", "Gone Notes", 1_000),
            KnownAppEntity(10101, "org.example.here", "Old Name", 1_000),
        ),
    )

    @Before
    fun install() {
        shadowOf(context.packageManager).installPackage(
            PackageInfo().apply {
                packageName = "org.example.here"
                applicationInfo = ApplicationInfo().apply {
                    packageName = "org.example.here"
                    name = "Here"
                    nonLocalizedLabel = "Here"
                    uid = 10101
                }
            },
        )
    }

    private fun name(key: String, vararg packages: String) = names.of(key, packages.toList()).let { it.name to it.kind }

    @Test
    fun anInstalledAppHasItsCurrentName() {
        assertEquals("Here" to NameKind.INSTALLED, name("org.example.here", "org.example.here"))
        assertEquals("Here" to NameKind.INSTALLED, name("uid:10101"))
    }

    @Test
    fun aRemovedAppKeepsTheNameMetronSaw() {
        assertEquals("Gone Notes (removed)" to NameKind.REMOVED, name("org.example.gone", "org.example.gone"))
        assertEquals("Gone Notes (removed)" to NameKind.REMOVED, name("uid:10105"))
    }

    @Test
    fun aPackageMetronNeverSawIsNamedFromTheListElseByItsPackage() {
        assertEquals("Signal (removed)" to NameKind.REMOVED, name("org.thoughtcrime.securesms"))
        assertEquals("org.example.never (removed)" to NameKind.REMOVED, name("org.example.never"))
    }

    @Test
    fun theNumberOfAUidSaysWhatItIs() {
        assertEquals("Here (other profile)" to NameKind.OTHER_PROFILE, name("uid:1010101", "org.example.here"))
        assertEquals("App in another profile" to NameKind.OTHER_PROFILE, name("uid:1010190"))
        // Not installed here says nothing about the other profile.
        assertEquals("Signal (other profile)" to NameKind.OTHER_PROFILE, name("uid:1010191", "org.thoughtcrime.securesms"))
        assertEquals("org.example.never (other profile)" to NameKind.OTHER_PROFILE, name("uid:1010192", "org.example.never"))
        assertEquals("Here (walled-off part)" to NameKind.SANDBOX, name("uid:20101"))
        assertEquals("Walled-off part of an app" to NameKind.SANDBOX, name("uid:20999"))
        assertEquals("Walled-off helper" to NameKind.ISOLATED, name("uid:99007"))
        assertEquals("Unknown app (ID 10999)" to NameKind.UNKNOWN, name("uid:10999"))
    }
}
