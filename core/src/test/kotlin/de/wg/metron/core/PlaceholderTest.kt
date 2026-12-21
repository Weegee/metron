// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaceholderTest {
    @Test
    fun coreVersionIsOne() = assertEquals(1, coreVersion())
}
