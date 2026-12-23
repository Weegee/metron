// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import de.wg.metron.core.advice.Setting
import de.wg.metron.core.advice.SettingState
import de.wg.metron.data.ChangeProblem
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/** Records the question about a change in its states across the render matrix with `make render`. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChangeDialogRenderTest(private val look: Look) {
    @get:Rule
    val compose = createComposeRule()

    private val use = ChangeUi(Setting.BACKGROUND_USE, "Music", "org.example.music", ChangeStep.ASK, SettingState.ALLOWED)

    private fun shoot(name: String, change: ChangeUi) {
        RuntimeEnvironment.setQualifiers("${look.lang}-w${look.widthDp}dp-h${look.heightDp}dp-${if (look.dark) "night" else "notnight"}")
        RuntimeEnvironment.setFontScale(look.fontScale)
        compose.mainClock.autoAdvance = false // The progress circle never comes to rest.
        compose.setContent { MetronTheme(dark = look.dark) { ChangeDialog(change, pageOf(change.setting), {}, {}, {}, {}) } }
        compose.mainClock.advanceTimeBy(500)
        compose.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/$name-${look.name}.png")
    }

    @Test fun askUse() = shoot("change-ask-use", use)
    @Test fun askData() = shoot("change-ask-data", use.copy(setting = Setting.BACKGROUND_DATA))
    @Test fun askDataShared() = shoot(
        "change-ask-data-shared",
        use.copy(setting = Setting.BACKGROUND_DATA, others = listOf("Music Store", "Podcasts")),
    )
    @Test fun askBack() = shoot(
        "change-ask-back", use.copy(from = SettingState.RESTRICTED, to = SettingState.ALLOWED, changeId = 11),
    )
    @Test fun reading() = shoot("change-reading", use.copy(step = ChangeStep.READING))
    @Test fun noShizuku() =
        shoot("change-problem-shizuku", use.copy(step = ChangeStep.PROBLEM, problem = ChangeProblem.NO_SHIZUKU))
    @Test fun notBack() = shoot(
        "change-problem-not-back", use.copy(step = ChangeStep.PROBLEM, problem = ChangeProblem.NOT_TAKEN_BACK, changeId = 11),
    )

    @Test fun interrupted() =
        shoot("change-problem-interrupted", use.copy(step = ChangeStep.PROBLEM, problem = ChangeProblem.INTERRUPTED))

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = Matrix.map { arrayOf<Any>(it) }
    }
}
