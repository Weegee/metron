// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.core.analysis.Level
import de.wg.metron.data.AccessLevel

/** Width beyond which the content stops growing and stays centred (tablets, landscape). */
val MaxContentWidth = 640.dp

/** A card or line of a page: as wide as the content may be, with the margin of the page. */
val PageWidth: Modifier = Modifier.widthIn(max = MaxContentWidth).fillMaxWidth().padding(horizontal = 16.dp)

/** The four pages of the bar at the bottom. */
enum class Page(val route: String, @StringRes val label: Int, @DrawableRes val icon: Int) {
    OVERVIEW("overview", R.string.page_overview, R.drawable.ic_tab_overview),
    HISTORY("history", R.string.page_history, R.drawable.ic_tab_history),
    FINDINGS("findings", R.string.page_findings, R.drawable.ic_tab_findings),
    BATTERY("battery", R.string.page_battery, R.drawable.ic_tab_battery),
}

/** What every page can do: change to another one, open the settings and read anew. */
class PageActions(
    val onPage: (Page) -> Unit = {},
    val onSettings: () -> Unit = {},
    val onHelp: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val snackbar: SnackbarHostState? = null,
)

/**
 * The frame of the four pages: title with help and the gear, the bar at the bottom and pull to refresh. Before the first
 * values there is a spinner or a line saying that they are on the way, else [content].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabPage(
    page: Page,
    state: StartUiState,
    actions: PageActions,
    barActions: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(page.label)) },
                actions = {
                    barActions()
                    val help = stringResource(R.string.help_title)
                    IconButton(
                        onClick = actions.onHelp,
                        modifier = Modifier.tourTarget(TourSteps.HELP, help, actions.onHelp),
                    ) {
                        Icon(painterResource(R.drawable.ic_help), contentDescription = help)
                    }
                    val settings = stringResource(R.string.settings_title)
                    IconButton(
                        onClick = actions.onSettings,
                        modifier = Modifier.tourTarget(TourSteps.SETTINGS, settings, actions.onSettings)
                            .tourTarget(TourSteps.DEBUG_LOG, settings, actions.onSettings),
                    ) {
                        Icon(painterResource(R.drawable.ic_gear), contentDescription = stringResource(R.string.settings_title))
                    }
                },
            )
        },
        bottomBar = { PageBar(page, openCount(state), actions.onPage) },
        snackbarHost = { actions.snackbar?.let { SnackbarHost(it) } },
    ) { inner ->
        PullToRefreshBox(
            isRefreshing = state.pulling,
            onRefresh = actions.onRefresh,
            modifier = Modifier.fillMaxSize().padding(inner),
            contentAlignment = Alignment.TopCenter,
        ) {
            when {
                state.loading -> CircularProgressIndicator(Modifier.padding(48.dp))
                !state.hasData -> EmptyStart(state.saveFailed, Modifier.widthIn(max = MaxContentWidth))
                else -> content()
            }
        }
    }
}

/** Four labels share the width: beyond this scale they would be cut off. The pages themselves follow the system. */
private const val BAR_FONT_SCALE = 1.3f

/** The bar at the bottom; the number of open findings stands at their page, and nothing when there are none. */
@Composable
private fun PageBar(current: Page, open: Int, onPage: (Page) -> Unit) {
    val context = LocalContext.current
    val format = remember(context) { Format(context) }
    val spoken = pluralStringResource(R.plurals.findings_open, open, open)
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, minOf(density.fontScale, BAR_FONT_SCALE))) {
        NavigationBar {
            Page.entries.forEach { page ->
                val marked = page == Page.FINDINGS && open > 0
                val step = when (page) {
                    Page.HISTORY -> TourSteps.HISTORY
                    Page.FINDINGS -> TourSteps.FINDINGS
                    else -> null
                }
                val label = stringResource(page.label)
                NavigationBarItem(
                    modifier = if (step == null) Modifier else Modifier.tourTarget(step, label) { onPage(page) },
                    selected = page == current,
                    onClick = { onPage(page) },
                    icon = {
                        BadgedBox(badge = {
                            if (marked) Badge(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError) {
                                Text(format.number(open.toDouble(), 0), Modifier.clearAndSetSemantics {})
                            }
                        }) { Icon(painterResource(page.icon), contentDescription = null) }
                    },
                    label = {
                        Text(
                            label,
                            maxLines = 1,
                            textAlign = TextAlign.Center,
                            modifier = if (marked) Modifier.semantics { contentDescription = spoken } else Modifier,
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun EmptyStart(saveFailed: Boolean, modifier: Modifier) {
    // Scrollable so that the pull to refresh works here too.
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // With full storage there is no first reading to wait for.
        if (saveFailed) NoticeRow(stringResource(R.string.start_save_failed))
        Text(stringResource(R.string.start_empty_title), style = MaterialTheme.typography.titleLarge)
        TermText(stringResource(R.string.start_empty_text), style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A block of a page on its own surface. */
@Composable
fun PageCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

/** The one locked row at the top of a page: what is missing, or why the deep values could not be read. */
@Composable
fun AccessNotice(state: StartUiState, onOpenAccess: () -> Unit, modifier: Modifier = Modifier) {
    if (state.checkinFailure != null && dumpFailed(state)) {
        LockedRow(stringResource(R.string.start_dump_failed, failureText(state.checkinFailure)), onOpenAccess, modifier)
    } else if (state.level != Level.DEEP) {
        val basic = state.level == Level.BASIC
        val title = stringResource(if (basic) R.string.locked_usage_title else R.string.locked_deep_title)
        val text = stringResource(if (basic) R.string.locked_usage_text else R.string.locked_deep_text)
        LockedRow(text, onOpenAccess, modifier.tourTarget(TourSteps.ACCESS, title, onOpenAccess), title = title)
    }
}

/** Whether [AccessNotice] draws anything. */
fun hasAccessNotice(state: StartUiState) = state.level != Level.DEEP || dumpFailed(state)

/** The deep values are granted, but reading them failed. */
fun dumpFailed(state: StartUiState) = state.checkinFailure != null && state.access?.level == AccessLevel.DEEP

@Composable
private fun failureText(code: String): String = stringResource(
    when (code) {
        "NO_ACCESS" -> R.string.failure_no_access
        "REFUSED" -> R.string.failure_refused
        "SERVICE_ERROR" -> R.string.failure_service_error
        "TIMEOUT" -> R.string.failure_timeout
        "TOO_LARGE" -> R.string.failure_too_large
        "IO" -> R.string.failure_io
        else -> R.string.failure_parse
    },
)
