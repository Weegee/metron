// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import de.wg.metron.data.shell.ShellUserService
import org.junit.Assert.assertEquals
import org.junit.Test
import rikka.shizuku.ShizukuApiConstants

class ShellUserServiceTest {
    /** Any other number leaves the helper process running after Metron has ended. */
    @Test
    fun theHelperKnowsTheNumberShizukuEndsItWith() {
        assertEquals(ShizukuApiConstants.USER_SERVICE_TRANSACTION_destroy, ShellUserService.TRANSACTION_DESTROY)
    }
}
