// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** How long daily values stay: what is selected, when the dialog warns and what it saves. */
@RunWith(RobolectricTestRunner::class)
class DaysDialogTest {
    @get:Rule
    val compose = createComposeRule()

    private val saved = mutableListOf<Int>()
    private var dismissed = 0

    private fun show(firstDay: LocalDate?) = compose.setContent {
        DaysDialog(
            DaysUi(730, 37_000, firstDay), LocalDate.of(2026, 12, 20), Format(LocalContext.current), { saved += it },
            { dismissed++ },
        )
    }

    @Test
    fun theChoiceIsSaved() {
        show(LocalDate.of(2026, 9, 1))
        compose.onNodeWithText("2 years").assertIsSelected()
        compose.onNodeWithText("5 years").performScrollTo().performClick()
        compose.onNodeWithText("Save").performClick()
        assertEquals(listOf(1825), saved)
    }

    @Test
    fun onlyShorteningBelowTheFirstDayWarns() {
        show(LocalDate.of(2026, 7, 1))
        compose.onNodeWithText("will be deleted", substring = true).assertDoesNotExist()
        compose.onNodeWithText("6 months").performScrollTo().performClick()
        compose.onNodeWithText("will be deleted", substring = true).assertDoesNotExist()
        compose.onNodeWithText("3 months").performScrollTo().performClick()
        compose.onNodeWithText("will be deleted", substring = true).assertExists()
        compose.onNodeWithText("Save and delete").performClick()
        assertEquals(listOf(90), saved)
    }

    @Test
    fun cancellingSavesNothing() {
        show(null)
        compose.onNodeWithText("1 year").performScrollTo().performClick()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(emptyList<Int>(), saved)
        assertEquals(1, dismissed)
    }
}
