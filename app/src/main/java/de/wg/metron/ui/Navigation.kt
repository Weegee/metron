// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.ui.graphics.asImageBitmap
import android.graphics.BitmapFactory
import android.animation.ValueAnimator
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import de.wg.metron.R
import de.wg.metron.core.analysis.SystemPart
import de.wg.metron.data.shell.ShizukuBridge
import de.wg.metron.export.ExportFormat
import de.wg.metron.export.ExportWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val REFRESH_EVERY_MS = 5L * 60 * 1000
/** The screen below moves by this part of the width. */
private const val PARALLAX = 4
private val SlideSpec = tween<IntOffset>(durationMillis = 300)

object Routes {
    const val START = "start"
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
        writer.write(format, checkNotNull(viewModel.state.value.report), ExportWriter.facts(viewModel.latest))
    override fun share(uri: Uri, format: ExportFormat) = context.startActivity(writer.shareIntent(uri, format.mime))
}

/**
 * Navigation of the app: start, app detail and system detail. Access and export open as sheets over the current
 * view, as in structure C; Back closes a sheet first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetronNavHost(viewModel: MainViewModel, exporter: Exporter? = null) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val export = exporter ?: remember(context, viewModel) { AppExporter(context, viewModel) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var accessOpen by rememberSaveable { mutableStateOf(false) }
    var exportOpen by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // Fresh values on every return to the app and then every 5 minutes while it is in front; no alarm, no service.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                viewModel.refresh()
                delay(REFRESH_EVERY_MS)
            }
        }
    }
    // Full screens slide sideways, the start screen moving a little with them; the back gesture drags the same slide.
    // Without this, navigation-compose shrinks the screen on the back gesture. No slide with animations turned off.
    val slide = ValueAnimator.areAnimatorsEnabled()
    fun <S> AnimatedContentTransitionScope<S>.forwardIn() = if (slide) slideIntoContainer(SlideDirection.Start, SlideSpec) else EnterTransition.None
    fun <S> AnimatedContentTransitionScope<S>.forwardOut() =
        if (slide) slideOutOfContainer(SlideDirection.Start, SlideSpec) { it / PARALLAX } else ExitTransition.None
    fun <S> AnimatedContentTransitionScope<S>.backIn() =
        if (slide) slideIntoContainer(SlideDirection.End, SlideSpec) { it / PARALLAX } else EnterTransition.None
    fun <S> AnimatedContentTransitionScope<S>.backOut() = if (slide) slideOutOfContainer(SlideDirection.End, SlideSpec) else ExitTransition.None
    val icons = remember(context) {
        PackageIcons(context) { name ->
            viewModel.knownIcon(name)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap()
        }
    }
    CompositionLocalProvider(LocalAppIcons provides icons) { NavHost(
        nav,
        startDestination = Routes.START,
        enterTransition = { forwardIn() },
        exitTransition = { forwardOut() },
        popEnterTransition = { backIn() },
        popExitTransition = { backOut() },
        predictivePopEnterTransition = { backIn() },
        predictivePopExitTransition = { backOut() },
    ) {
        composable(Routes.START) {
            StartScreen(
                state = state,
                onSelect = viewModel::select,
                onTab = viewModel::showTab,
                onOpenAccess = { accessOpen = true },
                onOpenApp = { nav.navigate(Routes.app(it)) },
                onOpenSystem = { nav.navigate(Routes.system(it)) },
                onExport = { exportOpen = true },
                snackbar = snackbar,
                onShowAllFindings = viewModel::showAllFindings,
                onRefresh = { viewModel.refresh(0L) },
                onCapacityWhenNew = viewModel::enterCapacityWhenNew,
            )
        }
        composable(Routes.APP) { entry ->
            val key = Uri.decode(entry.arguments?.getString("key").orEmpty())
            val detail by remember(key) { viewModel.appDetail(key) }.collectAsState(null)
            detail?.let {
                val target = remember(key) { AppSettings.target(context, key) }
                AppDetailScreen(it, { nav.popBackStack() }, { accessOpen = true }, { pkg -> AppSettings.open(context, pkg) }, target)
            }
        }
        composable(Routes.SYSTEM) { entry ->
            val part = runCatching { SystemPart.valueOf(entry.arguments?.getString("part").orEmpty()) }.getOrDefault(SystemPart.OTHER)
            val detail by remember(part) { viewModel.systemDetail(part) }.collectAsState(null)
            detail?.let { SystemDetailScreen(it, { nav.popBackStack() }, { accessOpen = true }) }
        }
    }
    }
    if (accessOpen) {
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val copied = stringResource(R.string.access_copied)
        ModalBottomSheet(onDismissRequest = { accessOpen = false }, sheetState = sheet) {
            AccessContent(
                access = state.access,
                onClose = { scope.launch { sheet.hide() }.invokeOnCompletion { accessOpen = false } },
                onUsageSettings = { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) },
                onCopy = {
                    copyCommands(context)
                    scope.launch { snackbar.showSnackbar(copied) }
                },
                onShizukuLink = { openPage(context, ShizukuUrl) },
                onShizukuConnect = {
                    scope.launch { ShizukuBridge(context).requestPermission().collect { viewModel.refresh() } }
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
