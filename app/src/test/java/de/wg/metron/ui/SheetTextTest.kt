// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What a screen reader says for the area beside a sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "de-w360dp-h800dp")
class SheetTextTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun theAreaBesideASheetIsNotCalledATable() {
        compose.setContent { OneSheet() }
        compose.onAllNodesWithContentDescription("Tabelle", substring = true).assertCountEquals(0)
        compose.onAllNodesWithContentDescription("Schließen").assertCountEquals(1)
    }

    @Composable
    private fun OneSheet() = ModalBottomSheet(onDismissRequest = {}) { Text("Test") }
}
