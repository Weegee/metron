// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.setup

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Confirmed steps and the asked notice stay; what is not known is ignored. */
@RunWith(RobolectricTestRunner::class)
class SetupMemoryTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val memory = SetupMemory(context)

    @Test
    fun confirmedStepsStayUntilForgotten() {
        assertEquals(emptySet<SetupStep>(), memory.confirmed)
        memory.confirm(SetupStep.PAIR)
        memory.confirm(SetupStep.OPTIONS)
        assertEquals(setOf(SetupStep.PAIR, SetupStep.OPTIONS), SetupMemory(context).confirmed)
        memory.forget(SetupStep.PAIR)
        assertEquals(setOf(SetupStep.OPTIONS), SetupMemory(context).confirmed)
    }

    @Test
    fun unknownNamesAreIgnored() {
        context.getSharedPreferences("setup", Context.MODE_PRIVATE).edit { putStringSet("confirmed", setOf("PAIR", "REBOOT")) }
        assertEquals(setOf(SetupStep.PAIR), memory.confirmed)
    }

    @Test
    fun theAskedNoticeStays() {
        assertFalse(memory.noticeAsked)
        memory.noticeAsked = true
        assertTrue(SetupMemory(context).noticeAsked)
    }
}
