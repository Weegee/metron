// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import de.wg.metron.setup.FROM_SETUP_NOTICE
import de.wg.metron.store.TourMemory
import de.wg.metron.ui.MainViewModel
import de.wg.metron.ui.MetronNavHost
import de.wg.metron.ui.MetronTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels { MainViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Debug.log.info("ui", "ui.create", "restored" to (savedInstanceState != null))
        val tour = TourMemory(this)
        // Someone who comes from the notification is in the middle of the setup.
        val tourByItself = !intent.getBooleanExtra(FROM_SETUP_NOTICE, false)
        setContent { MetronTheme { MetronNavHost(viewModel, tourMemory = tour, tourByItself = tourByItself) } }
    }
}
