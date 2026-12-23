// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import de.wg.metron.data.shell.ShellTarget
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellTargetTest {
    @Test
    fun anAppOfTheFirstUserIsValid() {
        assertTrue(ShellTarget("org.example.app", 10123).isValid)
    }

    @Test
    fun anythingElseIsNot() {
        val names = listOf(
            "android", "org.example.app;reboot", "-org.example", "org.example.app allow", "org.example\nx", "",
            "$(id).a", "a." + "b".repeat(300),
        )
        for (name in names) assertFalse(name, ShellTarget(name, 10123).isValid)
        for (uid in listOf(1000, 1010123, 99000)) assertFalse("$uid", ShellTarget("org.example.app", uid).isValid)
    }
}
