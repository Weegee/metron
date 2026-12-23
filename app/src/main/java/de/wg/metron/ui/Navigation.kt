// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import de.wg.metron.core.advice.Setting
import de.wg.metron.change.ChangeResult
import androidx.compose.ui.graphics.asImageBitmap
import android.graphics.BitmapFactory
import android.animation.ValueAnimator
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import de.wg.metron.R
import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.core.analysis.SystemPart
import de.wg.metron.data.shell.ShizukuBridge
import de.wg.metron.export.ExportFormat
import de.wg.metron.export.ExportWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val REFRESH_EVERY_MS = 5L * 60 * 1000
/** The screen below moves by this part of the width. */
private const val PARALLAX = 4
private val SlideSpec = tween<IntOffset>(durationMillis = 300)

/** The routes below the four pages of [Page]. */
object Routes {
    const val SETTINGS = "settings"
    const val APP = "app/{key}"
    const val SYSTEM = "system/{part}"
    fun app(key: String) = "app/${Uri.encode(key)}"
    fun system(part: SystemPart) = "system/${part.name}"
}

/** Export through [ExportWriter] with the report since the charge and the facts of the newest snapshot. */
class AppExporter(private val context: Context, private val viewModel: MainViewModel) : Exporter {
    private val writer = ExportWriter(context)
    override fun rawAvailable() = writer.rawAvailable()
    override fun write(format: ExportFormat): Uri =
        writer.write(format, checkNotNull(viewModel.state.value.report), ExportWriter.facts(viewModel.latest, viewModel.state.value.health?.capacityMah))
    override fun share(uri: Uri, format: ExportFormat) = context.startActivity(writer.shareIntent(uri, format.mime))
}

/**
 * Navigation of the app: the four pages of the bar at the bottom, and a level below them the settings, the app detail
 * and the system detail. Changing pages keeps what each had; Back leads to the overview first and then out. Access,
 * export and the capacity when new open over the current view; Back closes these first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetronNavHost(viewModel: MainViewModel, exporter: Exporter? = null) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val resources = LocalResources.current
    val export = exporter ?: remember(context, viewModel) { AppExporter(context, viewModel) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var accessOpen by rememberSaveable { mutableStateOf(false) }
    var exportOpen by rememberSaveable { mutableStateOf(false) }
    // Here and not on a page, so that the dialog is still open after a trip to the browser.
    var capacityOpen by rememberSaveable { mutableStateOf(false) }
    var daysOpen by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val shizuku = remember { ShizukuBridge(context.applicationContext) }
    var asking by remember { mutableStateOf<Job?>(null) }
    // Fresh values on every return to the app and then every 5 minutes while it is in front; no alarm, no service.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // What was lifted in Android's settings meanwhile is no longer listed as followed.
            viewModel.checkChanges()
            while (true) {
                viewModel.refresh()
                delay(REFRESH_EVERY_MS)
            }
        }
    }
    // A level up or down slides sideways, the screen below moving a little with it; the back gesture drags the same
    // slide. Without this, navigation-compose shrinks the screen on the back gesture. No slide with animations turned
    // off, and none between the pages of the bar, which lie side by side.
    val slide = ValueAnimator.areAnimatorsEnabled()
    val pages = remember { Page.entries.map { it.route }.toSet() }
    fun AnimatedContentTransitionScope<NavBackStackEntry>.moves() =
        slide && !(initialState.destination.route in pages && targetState.destination.route in pages)
    fun AnimatedContentTransitionScope<NavBackStackEntry>.forwardIn() =
        if (moves()) slideIntoContainer(SlideDirection.Start, SlideSpec) else EnterTransition.None
    fun AnimatedContentTransitionScope<NavBackStackEntry>.forwardOut() =
        if (moves()) slideOutOfContainer(SlideDirection.Start, SlideSpec) { it / PARALLAX } else ExitTransition.None
    fun AnimatedContentTransitionScope<NavBackStackEntry>.backIn() =
        if (moves()) slideIntoContainer(SlideDirection.End, SlideSpec) { it / PARALLAX } else EnterTransition.None
    fun AnimatedContentTransitionScope<NavBackStackEntry>.backOut() =
        if (moves()) slideOutOfContainer(SlideDirection.End, SlideSpec) else ExitTransition.None
    val icons = remember(context) {
        PackageIcons(context) { name ->
            viewModel.knownIcon(name)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap()
        }
    }
    val actions = PageActions(
        onPage = { page ->
            nav.navigate(page.route) {
                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        },
        onSettings = { nav.navigate(Routes.SETTINGS) { launchSingleTop = true } },
        onRefresh = { viewModel.refresh(0L) },
        snackbar = snackbar,
    )
    val change by viewModel.change.collectAsStateWithLifecycle()
    var sheetDone by remember { mutableStateOf(false) }
    val undo = stringResource(R.string.action_undo)
    val hidden = stringResource(R.string.findings_hidden)
    val fineApp = stringResource(R.string.findings_fine_app_done)
    val fineRule = stringResource(R.string.findings_fine_rule_done)
    val doneNote = stringResource(R.string.advice_done_note)
    val adviceHidden = stringResource(R.string.advice_hidden)
    val stopped = stringResource(R.string.advice_stopped)
    fun offerUndo(message: String, takeBack: () -> Unit) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(message, undo, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) takeBack()
        }
    }
    fun changed(question: ChangeUi, result: ChangeResult) {
        val text = when (result) {
            // What failed stands in the question itself.
            is ChangeResult.Failed -> return
            is ChangeResult.Done -> when {
                question.changeId != null -> R.string.change_taken_back
                question.setting == Setting.BACKGROUND_DATA -> R.string.change_done_data
                else -> R.string.change_done_use
            }
            is ChangeResult.Already -> R.string.change_already
            ChangeResult.Gone -> R.string.change_gone
        }
        sheetDone = true
        val note = if (result is ChangeResult.Done && question.changeId == null) " $doneNote" else ""
        val message = resources.getString(text, question.name) + note
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message, duration = SnackbarDuration.Long)
        }
    }
    val openAccess = { accessOpen = true }
    val openApp = { key: String -> nav.navigate(Routes.app(key)) }
    val openSystem = { part: SystemPart -> nav.navigate(Routes.system(part)) }
    CompositionLocalProvider(LocalAppIcons provides icons) { NavHost(
        nav,
        startDestination = Page.OVERVIEW.route,
        enterTransition = { forwardIn() },
        exitTransition = { forwardOut() },
        popEnterTransition = { backIn() },
        popExitTransition = { backOut() },
        predictivePopEnterTransition = { backIn() },
        predictivePopExitTransition = { backOut() },
    ) {
        composable(Page.OVERVIEW.route) {
            OverviewPage(state, actions, openAccess, openApp, openSystem)
        }
        composable(Page.HISTORY.route) {
            HistoryPage(state, actions, viewModel::select, viewModel::showTab, openAccess, openApp, openSystem) { exportOpen = true }
        }
        composable(Page.FINDINGS.route) {
            FindingsPage(
                state, actions, openAccess,
                onOpen = { if (it.kind != FindingKind.MODEM_ACTIVE) openApp(it.key) else openSystem(SystemPart.CELL) },
                onHide = { finding ->
                    viewModel.hide(finding)
                    offerUndo(hidden) { viewModel.unhide(finding) }
                },
                onFine = { finding ->
                    viewModel.markFine(finding)
                    val id = FindingMarks.fineId(finding.kind, finding.key)
                    val message = if (FindingMarks.appOf(id) != null) String.format(fineApp, finding.name) else fineRule
                    offerUndo(message) { viewModel.unmarkFine(id) }
                },
                onShowHidden = { state.hiddenFindings.forEach(viewModel::unhide) },
                onReportAgain = { viewModel.unmarkFine(it.id) },
                advice = AdviceActions(
                    follow = { a -> viewModel.follow(a) { id -> offerUndo(doneNote) { viewModel.endReaction(id) } } },
                    hide = { a -> viewModel.hideAdvice(a) { id -> offerUndo(adviceHidden) { viewModel.endReaction(id) } } },
                    fine = { a ->
                        viewModel.fineAdvice(a)
                        val id = viewModel.fineIdOf(a)
                        val message = if (FindingMarks.appOf(id) != null) String.format(fineApp, a.name) else fineRule
                        offerUndo(message) { viewModel.unmarkFine(id) }
                    },
                    end = {
                        viewModel.endReaction(it.id)
                        offerUndo(stopped) { viewModel.resumeReaction(it.id) }
                    },
                    more = { if (it != SYSTEM_SUBJECT) openApp(it) else openSystem(SystemPart.CELL) },
                    change = { a, setting -> viewModel.askChange(a, setting, ::changed) },
                    takeBack = { viewModel.askTakeBack(it, ::changed) },
                ),
                problem = change?.step == ChangeStep.PROBLEM,
                closeSheet = sheetDone,
                onSheetClosed = { sheetDone = false },
            )
        }
        composable(Page.BATTERY.route) {
            BatteryPage(state, actions) { capacityOpen = true }
        }
        composable(Routes.SETTINGS) {
            SettingsPage(state, { nav.navigateUp() }, openAccess, { capacityOpen = true }, { daysOpen = true },
                { exportOpen = true }, snackbar)
        }
        composable(Routes.APP) { entry ->
            val key = Uri.decode(entry.arguments?.getString("key").orEmpty())
            val detail by remember(key) { viewModel.appDetail(key) }.collectAsState(null)
            detail?.let {
                val pages = remember(key, it.isProtected, it.findings) { detailPages(context, it) }
                AppDetailScreen(it, { nav.navigateUp() }, { accessOpen = true }, { page -> AppSettings.open(context, page, key) }, pages)
            }
        }
        composable(Routes.SYSTEM) { entry ->
            val part = runCatching { SystemPart.valueOf(entry.arguments?.getString("part").orEmpty()) }.getOrDefault(SystemPart.OTHER)
            val detail by remember(part) { viewModel.systemDetail(part) }.collectAsState(null)
            detail?.let { SystemDetailScreen(it, { nav.navigateUp() }, { accessOpen = true }) }
        }
    }
    }
    change?.let {
        ChangeDialog(
            it,
            page = remember(it.setting, it.packageName) { AppSettings.page(context, pageOf(it.setting), it.packageName) },
            onConfirm = { viewModel.confirmChange(::changed) },
            onDismiss = viewModel::dismissChange,
            onOpenPage = { AppSettings.open(context, pageOf(it.setting), it.packageName) },
            onByHand = { viewModel.tookBackByHand(::changed) },
        )
    }
    // Also without any reading there is a capacity when new to enter; while loading it is not known yet.
    if (capacityOpen && !state.loading) {
        CapacityEntry(
            state.health ?: HealthUi(cycleCount = null, temperatureDeciC = null, capacityMah = null),
            onSave = { capacityOpen = false; viewModel.enterCapacityWhenNew(it) },
            onDismiss = { capacityOpen = false },
        )
    }
    val kept = state.days
    if (daysOpen && kept != null) {
        val format = remember(context) { Format(context) }
        DaysDialog(
            kept, format.day(state.nowMs), format,
            onSave = { daysOpen = false; viewModel.keepDaysFor(it) },
            onDismiss = { daysOpen = false },
        )
    }
    if (accessOpen) {
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val copied = stringResource(R.string.access_copied)
        ModalBottomSheet(onDismissRequest = { accessOpen = false }, sheetState = sheet) {
            AccessContent(
                access = state.access,
                onClose = { scope.launch { sheet.hide() }.invokeOnCompletion { accessOpen = false } },
                onUsageSettings = { AppSettings.openUsageAccess(context) },
                onCopy = {
                    copyCommands(context)
                    scope.launch { snackbar.showSnackbar(copied) }
                },
                onShizukuLink = { openPage(context, ShizukuUrl) },
                onShizukuConnect = {
                    asking?.cancel()
                    asking = scope.launch { shizuku.requestPermission().collect { viewModel.refresh() } }
                },
            )
        }
    }
    if (exportOpen) {
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val failed = stringResource(R.string.export_failed)
        val retry = stringResource(R.string.export_retry)
        fun run(format: ExportFormat) {
            scope.launch {
                val uri = runCatching { withContext(Dispatchers.IO) { export.write(format) } }
                uri.onSuccess { export.share(it, format) }.onFailure { e ->
                    val result = snackbar.showSnackbar(String.format(failed, e.message ?: e.javaClass.simpleName), retry)
                    if (result == SnackbarResult.ActionPerformed) run(format)
                }
            }
        }
        ModalBottomSheet(onDismissRequest = { exportOpen = false }, sheetState = sheet) {
            val format = remember(context) { Format(context) }
            ExportContent(
                rawAvailable = remember { export.rawAvailable() },
                period = state.sinceMs?.let { stringResource(R.string.export_sheet_period, format.dateTime(it)) },
                onPick = { format -> scope.launch { sheet.hide() }.invokeOnCompletion { exportOpen = false; run(format) } },
                onClose = { scope.launch { sheet.hide() }.invokeOnCompletion { exportOpen = false } },
                onOpenAccess = { exportOpen = false; accessOpen = true },
            )
        }
    }
}

/** Opens [url] in another app; false when none can, instead of a crash. */
fun openPage(context: Context, url: String): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    true
} catch (_: ActivityNotFoundException) {
    false
}

fun copyCommands(context: Context) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard.setPrimaryClip(ClipData.newPlainText("adb", AdbCommands.joinToString("\n")))
}
