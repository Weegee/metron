// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

/** The overview with the tour over it, as the navigation puts them together. */
@Composable
fun Toured(tour: Tour, state: StartUiState) {
    val shown = TourSteps.shown(state.level)
    CompositionLocalProvider(LocalTour provides tour, LocalAppIcons provides DrawnIcons) {
        Box(propagateMinConstraints = true) {
            Overview(state)
            TourOverlay(tour, state.level, { tour.move(-1, shown) }, { tour.move(1, shown) }, tour::end)
        }
    }
}
