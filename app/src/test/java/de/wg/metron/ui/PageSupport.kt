// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.runtime.Composable

/** The pages with nothing to do on a tap, for tests and renders. */
@Composable
fun Overview(state: StartUiState) = OverviewPage(state, PageActions(), {}, {}, {})

@Composable
fun History(state: StartUiState, onSelect: (Pair<Long, Long>?) -> Unit = {}) =
    HistoryPage(state, PageActions(), onSelect, {}, {}, {}, {}, {})

@Composable
fun Findings(state: StartUiState, onShowHidden: () -> Unit = {}) =
    FindingsPage(state, PageActions(), {}, {}, {}, {}, onShowHidden, {})

@Composable
fun Battery(state: StartUiState) = BatteryPage(state, PageActions()) {}

@Composable
fun Settings(state: StartUiState) = SettingsPage(state, {}, {}, {}, {}, {})
