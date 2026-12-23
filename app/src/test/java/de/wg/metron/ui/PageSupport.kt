// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import de.wg.metron.core.advice.Setting
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import de.wg.metron.core.advice.page
import org.robolectric.Shadows.shadowOf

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

@Composable
fun AdviceSheetOf(index: Int) = AdviceSheetOf(UiFixtures.advice.advice[index])

@Composable
fun AdviceSheetOf(a: AdviceUi, canChange: Boolean = false) = Sheet {
    val onChange: ((Setting) -> Unit)? = if (canChange) ({}) else null
    AdviceSheet(a, Format(LocalContext.current), UiFixtures.now, {}, {}, {}, {}, a.advice.page, {}, onChange)
}

@Composable
fun TipSheetOf(index: Int, actions: TipActions = TipActions()) = Sheet {
    val tips = UiFixtures.tips.tips!!
    TipSheet(tips.offered[index], tips.phone, Format(LocalContext.current), actions) {}
}

/** Installs invented apps: one that is not installed counts as removed and gets no recommendation. */
fun installApps(context: Context, vararg names: String) = names.forEach { name ->
    shadowOf(context.packageManager).installPackage(
        PackageInfo().apply {
            packageName = name
            applicationInfo = ApplicationInfo().apply { packageName = name; nonLocalizedLabel = name }
        },
    )
}
