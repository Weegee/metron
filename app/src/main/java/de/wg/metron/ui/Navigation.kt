// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import de.wg.metron.R
import de.wg.metron.data.shell.ShizukuBridge
import kotlinx.coroutines.launch

object Routes {
    const val START = "start"
    const val APP = "app/{key}"
    const val SYSTEM = "system/{part}"
    fun app(key: String) = "app/${Uri.encode(key)}"
    fun system(part: String) = "system/$part"
}

/**
 * Navigation of the app. The access opens as a sheet over the start view, as in structure C; Back closes the
 * sheet first. The detail routes come with plan 010.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetronNavHost(viewModel: MainViewModel, detail: DetailRoutes = DetailRoutes.None) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    var accessOpen by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshAccess() }
    NavHost(nav, startDestination = Routes.START) {
        composable(Routes.START) {
            StartScreen(
                state = state,
                onSelect = viewModel::select,
                onTab = viewModel::showTab,
                onOpenAccess = { accessOpen = true },
                onOpenApp = { if (detail != DetailRoutes.None) nav.navigate(Routes.app(it)) },
                onOpenSystem = { if (detail != DetailRoutes.None) nav.navigate(Routes.system(it.name)) },
                onExport = { detail.export() },
                snackbar = snackbar,
            )
        }
        detail.register(this, nav, state) { accessOpen = true }
    }
    if (accessOpen) {
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val copied = androidx.compose.ui.res.stringResource(R.string.access_copied)
        ModalBottomSheet(onDismissRequest = { accessOpen = false }, sheetState = sheet) {
            AccessContent(
                access = state.access,
                onClose = { scope.launch { sheet.hide() }.invokeOnCompletion { accessOpen = false } },
                onUsageSettings = { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) },
                onCopy = {
                    copyCommands(context)
                    scope.launch { snackbar.showSnackbar(copied) }
                },
                onShizukuLink = { context.startActivity(Intent(Intent.ACTION_VIEW, ShizukuUrl.toUri())) },
                onShizukuConnect = {
                    scope.launch { ShizukuBridge(context).requestPermission().collect { viewModel.refreshAccess() } }
                },
            )
        }
    }
}

fun copyCommands(context: Context) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard.setPrimaryClip(ClipData.newPlainText("adb", AdbCommands.joinToString("\n")))
}

/** Hook for the detail views and the export of plan 010; [None] keeps the start view alone. */
open class DetailRoutes {
    open fun register(
        builder: androidx.navigation.NavGraphBuilder,
        nav: androidx.navigation.NavHostController,
        state: StartUiState,
        onOpenAccess: () -> Unit,
    ) = Unit

    open fun export() = Unit

    object None : DetailRoutes()
}
