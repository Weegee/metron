// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** The battery itself: its state, its capacity and what it shows today. */
@Composable
fun BatteryPage(state: StartUiState, actions: PageActions, onCapacityWhenNew: () -> Unit) {
    val context = LocalContext.current
    val format = remember(context) { Format(context) }
    TabPage(Page.BATTERY, state, actions) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            state.health?.let { health ->
                PageCard(PageWidth) { BatteryHealth(health, format, onCapacityWhenNew) }
            }
        }
    }
}
