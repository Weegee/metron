// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron

import androidx.work.testing.WorkManagerTestInitHelper

/** The app for Robolectric tests: WorkManager runs in test mode, so scheduling in onCreate works. */
class TestMetronApp : MetronApp() {
    override fun onCreate() {
        WorkManagerTestInitHelper.initializeTestWorkManager(this)
        super.onCreate()
    }
}
