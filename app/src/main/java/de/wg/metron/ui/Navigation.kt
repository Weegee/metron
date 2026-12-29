// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import de.wg.metron.Debug
import de.wg.metron.core.advice.Setting
import de.wg.metron.change.ChangeResult
import androidx.compose.ui.graphics.asImageBitmap
import android.graphics.BitmapFactory
import android.Manifest
import android.animation.ValueAnimator
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntOffset
import androidx.core.net.toUri
import androidx.compose.runtime.produceState
import de.wg.metron.core.tips.NowHint
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import de.wg.metron.R
import de.wg.metron.core.advice.FixPage
import de.wg.metron.core.analysis.FindingKind
import de.wg.metron.core.analysis.SystemPart
import de.wg.metron.core.analysis.SystemPlace
import de.wg.metron.data.AccessDetector
import de.wg.metron.data.AccessState
import de.wg.metron.export.ExportFormat
import de.wg.metron.export.ExportWriter
import de.wg.metron.setup.SetupGoal
import de.wg.metron.setup.SetupStep
import de.wg.metron.setup.SetupUi
import de.wg.metron.setup.SetupViewModel
import de.wg.metron.setup.reached
import de.wg.metron.store.TourMemory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val REFRESH_EVERY_MS = 5L * 60 * 1000
/** How often an open page of a part looks again at what is true right now. */
private const val HINT_EVERY_MS = 5_000L
/** The screen below moves by this part of the width. */
private const val PARALLAX = 4
private val SlideSpec = tween<IntOffset>(durationMillis = 300)

/** The routes below the four pages of [Page]. */
object Routes {
    const val SETTINGS = "settings"
    const val HELP = "help"
    const val APP = "app/{key}"
    const val SYSTEM = "system/{part}?component={component}"
    const val SETUP = "setup"
    const val SETUP_STEPS = "setup/steps/{goal}"
    const val SETUP_COMPUTER = "setup/computer"
    /** The steps a computer needs done on the phone first. */
    const val SETUP_COMPUTER_STEPS = "setup/computer/steps"
    const val SETUP_DONE = "setup/done/{goal}"
    fun app(key: String) = "app/${Uri.encode(key)}"
    fun system(place: SystemPlace) =
        "system/${place.part.name}" + place.component?.let { "?component=${Uri.encode(it)}" }.orEmpty()
    fun setupSteps(goal: SetupGoal) = "setup/steps/${goal.name}"
    fun setupDone(goal: SetupGoal) = "setup/done/${goal.name}"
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
 * Navigation of the app: the four pages of the bar at the bottom, and a level below them the settings, the app detail,
 * the system detail and the setup with its screens. Changing pages keeps what each had; Back leads to the overview
 * first and then out. Export and the capacity when new open over the current view; Back closes these first.
 *
 * The introduction lies over all of it. It starts by itself only with a [tourMemory], and not when [tourByItself] is
 * false; the settings start it either way.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun MetronNavHost(
    viewModel: MainViewModel,
    exporter: Exporter? = null,
    setupFactory: ViewModelProvider.Factory = SetupViewModel.Factory,
    tourMemory: TourMemory? = null,
    tourByItself: Boolean = true,
) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val resources = LocalResources.current
    val export = exporter ?: remember(context, viewModel) { AppExporter(context, viewModel) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var exportOpen by rememberSaveable { mutableStateOf(false) }
    // Here and not on a page, so that the dialog is still open after a trip to the browser.
    var capacityOpen by rememberSaveable { mutableStateOf(false) }
    var daysOpen by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // One for all screens of the setup, owned by the activity and made when the first of them opens.
    val activityStore = checkNotNull(LocalViewModelStoreOwner.current)
    val setupModel: @Composable () -> SetupViewModel = { viewModel(activityStore, factory = setupFactory) }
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
        onHelp = { nav.navigate(Routes.HELP) { launchSingleTop = true } },
        onRefresh = { viewModel.refresh(0L, byHand = true) },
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
    val tipHidden = stringResource(R.string.tip_fine_done)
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
    val openAccess = { nav.navigate(Routes.SETUP) { launchSingleTop = true } }
    val openApp = { key: String -> nav.navigate(Routes.app(key)) }
    val openSystem = { place: SystemPlace -> nav.navigate(Routes.system(place)) }
    val openTips = { actions.onPage(Page.FINDINGS) }
    // What the person can do with a finding and a recommendation, on the Findings page and on an app's page.
    fun hideFinding(finding: FindingUi) {
        viewModel.hide(finding)
        offerUndo(hidden) { viewModel.unhide(finding) }
    }
    fun fineFinding(finding: FindingUi) {
        viewModel.markFine(finding)
        val id = FindingMarks.fineId(finding.kind, finding.key)
        val message = if (FindingMarks.appOf(id) != null) String.format(fineApp, finding.name) else fineRule
        offerUndo(message) { viewModel.unmarkFine(id) }
    }
    val adviceActions = AdviceActions(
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
        more = { if (it != SYSTEM_SUBJECT) openApp(it) else openSystem(SystemPlace(SystemPart.CELL)) },
        change = { a, setting -> viewModel.askChange(a, setting, ::changed) },
        takeBack = { viewModel.askTakeBack(it, ::changed) },
    )
    val tour = rememberSaveable(saver = Tour.saver(tourMemory)) { Tour(tourMemory) }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val shown = TourSteps.shown(state)
    LaunchedEffect(route) { route?.let { tour.arrived(it, shown) } }
    LaunchedEffect(shown) { tour.keepTo(shown) }
    val ready = !state.loading && state.hasData
    // Never over a dialog or a sheet; the setup and the pages of one app are other routes.
    val calm = !exportOpen && !capacityOpen && !daysOpen && change == null
    LaunchedEffect(ready, route, calm) {
        if (ready && calm && tourByItself && route == Page.OVERVIEW.route) tour.offer(shown)
    }
    val step = tour.run?.current
    // Only once the element stands: before that nothing may be blocked. Derived, as places change while scrolling.
    val placed by remember(tour, step) { derivedStateOf { step != null && tour.placeOf(step)?.seen?.isEmpty == false } }
    // A page that still slides in is waited for, so that the frame does not slide with it.
    val settled = entry?.lifecycle?.currentStateAsState()?.value == Lifecycle.State.RESUMED
    val touring = placed && settled && ready && step != null && step in tour.steps(shown) &&
        step.pages.any { it.route == route }
    // A button of the card leads to the overview when the element of its step is not on this page.
    fun walk(move: () -> Unit) {
        move()
        val next = tour.run?.current ?: return
        if (next.pages.none { it.route == route }) actions.onPage(Page.OVERVIEW)
    }
    // The focus goes into the card and, when the tour is over, back to where it was.
    val behind = remember { FocusRequester() }
    var focusKept by remember { mutableStateOf(false) }
    LaunchedEffect(touring) {
        if (touring) {
            focusKept = behind.saveFocusedChild()
        } else if (focusKept) {
            focusKept = false
            behind.restoreFocusedChild()
        }
    }
    CompositionLocalProvider(LocalAppIcons provides icons, LocalTour provides tour) { Box(propagateMinConstraints = true) {
    // Blocked for the keyboard and for a screen reader while the tour shows; touches are blocked by the tour itself.
    Box(
        Modifier.focusRequester(behind)
            .focusProperties { if (touring) onEnter = { cancelFocusChange() } }
            .focusGroup()
            .then(if (touring) Modifier.clearAndSetSemantics {} else Modifier),
        propagateMinConstraints = true,
    ) { CompositionLocalProvider(LocalAllTerms provides { nav.navigate(Routes.HELP) { launchSingleTop = true } }) { NavHost(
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
            // The tips are worked out when their page comes to the front, also on the way back from Android's settings.
            LifecycleResumeEffect(viewModel) {
                viewModel.loadTips()
                onPauseOrDispose {}
            }
            FindingsPage(
                state, actions, openAccess,
                onOpen = { if (it.kind != FindingKind.MODEM_ACTIVE) openApp(it.key) else openSystem(SystemPlace(SystemPart.CELL)) },
                onHide = ::hideFinding,
                onFine = ::fineFinding,
                onShowHidden = { state.hiddenFindings.forEach(viewModel::unhide) },
                onReportAgain = { viewModel.unmarkFine(it.id) },
                advice = adviceActions,
                problem = change?.step == ChangeStep.PROBLEM,
                closeSheet = sheetDone,
                onSheetClosed = { sheetDone = false },
                tips = TipActions(
                    openPage = { AppSettings.openTip(context, it) },
                    openSource = { openPage(context, it) },
                    hide = { kind ->
                        viewModel.hideTip(kind, true)
                        offerUndo(tipHidden) { viewModel.hideTip(kind, false) }
                    },
                    show = { viewModel.hideTip(it, false) },
                ),
            )
        }
        composable(Page.BATTERY.route) {
            BatteryPage(state, actions) { capacityOpen = true }
        }
        composable(Routes.HELP) {
            HelpPage({ nav.navigateUp() }) {
                tour.again(shown)
                nav.popBackStack(Page.OVERVIEW.route, inclusive = false)
            }
        }
        composable(Routes.SETTINGS) {
            SettingsPage(state, { nav.navigateUp() }, openAccess, { capacityOpen = true }, { daysOpen = true },
                { exportOpen = true }, snackbar,
                debugLog = remember { Debug.log }) {
                tour.again(shown)
                nav.popBackStack(Page.OVERVIEW.route, inclusive = false)
            }
        }
        composable(Routes.APP) { entry ->
            val key = Uri.decode(entry.arguments?.getString("key").orEmpty())
            // Values older than the reading of the front gives are read once on opening; no timer of its own.
            LaunchedEffect(key) { viewModel.refresh(REFRESH_EVERY_MS) }
            val detail by remember(key) { viewModel.appDetail(key) }.collectAsStateWithLifecycle(null)
            detail?.let {
                val pages = remember(key, it.isProtected, it.findings) { detailPages(context, it) }
                AppDetailScreen(
                    it, { nav.navigateUp() }, openAccess, { page -> AppSettings.open(context, page, key) }, pages,
                    actions = AppPageActions(
                        adviceActions, ::hideFinding, ::fineFinding, viewModel::unmarkFine, viewModel::showHidden,
                    ),
                    snackbar = snackbar,
                    problem = change?.step == ChangeStep.PROBLEM,
                    closeSheet = sheetDone,
                    onSheetClosed = { sheetDone = false },
                    onOpenSystem = openSystem,
                    onTips = openTips,
                )
            }
        }
        composable(Routes.SYSTEM, arguments = listOf(navArgument("component") { nullable = true })) { entry ->
            val part = runCatching { SystemPart.valueOf(entry.arguments?.getString("part").orEmpty()) }.getOrDefault(SystemPart.OTHER)
            val place = SystemPlace(part, entry.arguments?.getString("component").takeIf { part == SystemPart.OTHER })
            val detail by remember(place) { viewModel.systemDetail(place) }.collectAsStateWithLifecycle(null)
            // Read only while this page is in front, so that a hint goes away when it stops being true.
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            val hints by produceState(emptyList<NowHint>(), place, lifecycle) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    while (true) {
                        value = viewModel.nowHints(place)
                        delay(HINT_EVERY_MS)
                    }
                }
            }
            detail?.let {
                SystemDetailScreen(it, { nav.navigateUp() }, openAccess, openApp, openSystem, hints, openTips)
            }
        }
        setupScreens(nav, setupModel, viewModel, actions, snackbar)
    } } }
    if (touring) {
        TourOverlay(
            tour, state,
            onBack = { walk { tour.move(-1, shown) } },
            onNext = { walk { tour.move(1, shown) } },
            onEnd = tour::end,
        )
    }
    } }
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
    if (exportOpen) {
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val failed = stringResource(R.string.export_failed)
        val retry = stringResource(R.string.export_retry)
        fun run(format: ExportFormat) {
            scope.launch {
                val uri = runCatching { withContext(Dispatchers.IO) { export.write(format) } }
                Debug.log.info("export", "export.written", "format" to format.name, "result" to uri.isSuccess)
                uri.onSuccess { export.share(it, format) }.onFailure { e ->
                    Debug.log.error("export", "export.failed", "format" to format.name, error = e)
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
                onOpenAccess = { exportOpen = false; openAccess() },
            )
        }
    }
}

/** The screens of the setup. Back leads one level up; the X leaves it for where it was opened. */
private fun NavGraphBuilder.setupScreens(
    nav: NavController,
    model: @Composable () -> SetupViewModel,
    viewModel: MainViewModel,
    actions: PageActions,
    snackbar: SnackbarHostState,
) {
    fun go(route: String) = nav.navigate(route) { launchSingleTop = true }
    /** Over everything above the setup's first screen, so that Back leads there. */
    fun finish(goal: SetupGoal) = nav.navigate(Routes.setupDone(goal)) {
        popUpTo(Routes.SETUP)
        launchSingleTop = true
    }
    fun close(setup: SetupViewModel) {
        setup.dismissUnlock()
        setup.hideSteps()
        nav.popBackStack(Routes.SETUP, inclusive = true)
    }
    composable(Routes.SETUP) { entry ->
        val setup = model()
        val ui = watched(setup, viewModel)
        val context = LocalContext.current
        val front = nav.inFront(entry)
        // Back from the steps: what belongs to them goes.
        LaunchedEffect(front) {
            if (front) {
                setup.dismissUnlock()
                setup.hideSteps()
            }
        }
        fun start(goal: SetupGoal) {
            setup.start(goal)
            go(Routes.setupSteps(goal))
        }
        SetupOverview(
            ui,
            onBack = { nav.navigateUp() },
            onUsageAccess = { AppSettings.openUsageAccess(context) },
            onSee = { start(SetupGoal.SEE) },
            onChange = { start(SetupGoal.CHANGE) },
            onComputer = { go(Routes.SETUP_COMPUTER) },
        )
    }
    composable(Routes.SETUP_STEPS) { entry ->
        val setup = model()
        val ui = watched(setup, viewModel)
        val goal = entry.setupGoal()
        val front = nav.inFront(entry)
        val reached = ui.phone?.reached(goal) == true
        LaunchedEffect(reached, front) { if (reached && front) finish(goal) }
        SetupStepScreen(ui, setupActions(setup, ui), { close(setup) }, { go(Routes.SETUP_COMPUTER) })
    }
    composable(Routes.SETUP_COMPUTER) { entry ->
        val setup = model()
        val ui = watched(setup, viewModel)
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val copied = stringResource(R.string.access_copied)
        val front = nav.inFront(entry)
        val reached = ui.phone?.reached(SetupGoal.SEE)
        // Only the commands taking effect lead on: the last step also offers this screen once use per app is there.
        var missing by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(reached, front) {
            if (reached == false) missing = true
            if (reached == true && missing && front) finish(SetupGoal.SEE)
        }
        SetupComputerScreen(
            ui,
            snackbar,
            onBack = { nav.navigateUp() },
            onShowSteps = { go(Routes.SETUP_COMPUTER_STEPS) },
            onDeveloperOptions = { AppSettings.openDeveloperOptions(context, AppSettings.ROW_USB) },
            onSend = { sendCommands(context) },
            onCopy = {
                copyCommands(context)
                scope.launch { snackbar.showSnackbar(copied) }
            },
        )
    }
    composable(Routes.SETUP_COMPUTER_STEPS) { entry ->
        val setup = model()
        val ui = watched(setup, viewModel)
        val front = nav.inFront(entry)
        val step = ui.phone?.computerStep()
        val ready = ui.phone != null && step == null
        LaunchedEffect(ready, front) { if (ready && front) nav.popBackStack() }
        SetupStepScreen(
            ui.copy(step = step, justDone = null), setupActions(setup, ui), { close(setup) }, { nav.popBackStack() },
        )
    }
    composable(Routes.SETUP_DONE) { entry ->
        val setup = model()
        val ui = watched(setup, viewModel)
        val context = LocalContext.current
        val goal = entry.setupGoal()
        SetupDoneScreen(
            goal,
            ui.phone?.access,
            onClose = { close(setup) },
            onDeveloperOptions = { AppSettings.openDeveloperOptions(context) },
            onNext = {
                nav.popBackStack(Page.OVERVIEW.route, inclusive = false)
                if (goal == SetupGoal.CHANGE) actions.onPage(Page.FINDINGS)
            },
        )
    }
}

private fun NavBackStackEntry.setupGoal(): SetupGoal =
    SetupGoal.entries.firstOrNull { it.name == arguments?.getString("goal") } ?: SetupGoal.SEE

/** True while [entry] is the screen on top, not one that slides away or shows behind the back gesture. */
@Composable
private fun NavController.inFront(entry: NavBackStackEntry): Boolean {
    val current by currentBackStackEntryAsState()
    return current?.id == entry.id
}

/**
 * The state of the setup, read while its screen is in front: on every return and when Shizuku starts or stops. A level
 * found changed also refreshes the pages, so that they agree with the setup.
 */
@Composable
private fun watched(setup: SetupViewModel, viewModel: MainViewModel): SetupUi {
    val ui by setup.ui.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, setup) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            setup.check()
            setup.watch().collect()
        }
    }
    val levels = ui.phone?.access?.levels()
    LaunchedEffect(levels) {
        if (levels != null && levels != viewModel.state.value.access?.levels()) viewModel.refresh(0L)
    }
    return ui
}

private fun AccessState.levels() = listOf(usageAccess, deepSource, shizukuRunning && shizukuPermitted)

/** What the steps do on this phone. */
@Composable
private fun setupActions(setup: SetupViewModel, ui: SetupUi): SetupActions {
    val context = LocalContext.current
    // Whatever the answer, the person wanted Shizuku; without the permission there is no notification.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        setup.showSteps()
        AppSettings.openShizuku(context)
    }
    return SetupActions(
        openShizukuPage = { openPage(context, ShizukuDownloadUrl) },
        openAboutPhone = { AppSettings.openAboutPhone(context) },
        openDeveloperOptions = { AppSettings.openDeveloperOptions(context, it) },
        openShizuku = {
            val pairing = ui.step == SetupStep.PAIR
            if (pairing && setup.askForNotice()) {
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                if (pairing) setup.showSteps()
                AppSettings.openShizuku(context)
            }
        },
        openShizukuBattery = { AppSettings.open(context, FixPage.APP_BATTERY, AccessDetector.SHIZUKU_PACKAGE) },
        confirm = setup::confirm,
        pairAgain = setup::pairAgain,
        unlock = setup::unlock,
        confirmUnlock = setup::confirmUnlock,
        dismissUnlock = setup::dismissUnlock,
    )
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

/** Offers the commands to another app, to get them to the computer. */
private fun sendCommands(context: Context) {
    val text = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, AdbCommands.joinToString("\n"))
    context.startActivity(Intent.createChooser(text, null))
}
