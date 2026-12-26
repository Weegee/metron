// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createComposeRule
import java.util.TimeZone
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Records every page and the chart sheet in its states across the render matrix with `make render`. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PagesRenderTest(private val look: Look) {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun zone() = TimeZone.setDefault(TimeZone.getTimeZone(UiFixtures.zone))

    @Test fun firstStart() = compose.render("overview-first", look) { Overview(UiFixtures.firstStart) }
    @Test fun overviewBasic() = compose.render("overview-basic", look) { Overview(UiFixtures.basic) }
    @Test fun overviewUsage() = compose.render("overview-usage", look) { Overview(UiFixtures.usage) }
    @Test fun overviewDeep() = compose.render("overview-deep", look) { Overview(UiFixtures.deep) }
    @Test fun overviewOthers() = compose.render("overview-others", look) { Overview(UiFixtures.deepOthers) }
    @Test fun historyOthers() = compose.render("history-others", look) { History(UiFixtures.deepOthers.copy(tab = ListTab.SYSTEM)) }
    @Test fun overviewCharging() = compose.render("overview-charging", look) { Overview(UiFixtures.charging) }
    @Test fun overviewDumpError() = compose.render("overview-dump-error", look) { Overview(UiFixtures.dumpError) }
    @Test fun overviewSharesPending() = compose.render("overview-early", look) { Overview(UiFixtures.deepEarly) }
    @Test fun overviewNoCpu() = compose.render("overview-no-cpu", look) { Overview(UiFixtures.deepNoCpu) }
    @Test fun overviewRest() = compose.render("overview-rest", look) { Overview(UiFixtures.deepRest) }
    @Test fun historyRestSystem() = compose.render("history-rest-system", look) { History(UiFixtures.deepRestSystem) }
    @Test fun historyBasic() = compose.render("history-basic", look) { History(UiFixtures.basic) }
    @Test fun historyUsageSystem() = compose.render("history-usage-system", look) { History(UiFixtures.usageSystem) }
    @Test fun historyDeep() = compose.render("history-deep", look) { History(UiFixtures.deep) }
    @Test fun historySelected() = compose.render("history-selected", look) { History(UiFixtures.deepSelected) }
    @Test fun historySystem() = compose.render("history-system", look) { History(UiFixtures.deepSystem) }
    @Test fun historySharesPendingSystem() = compose.render("history-early-system", look) { History(UiFixtures.deepEarlySystem) }
    @Test fun overviewSaveFailed() = compose.render("overview-save-failed", look) { Overview(UiFixtures.deep.copy(saveFailed = true)) }
    @Test fun findingsBasic() = compose.render("findings-basic", look) { Findings(UiFixtures.basic) }
    @Test fun findingsOneHidden() = compose.render("findings-hidden", look) {
        Findings(UiFixtures.deep.copy(findings = UiFixtures.deep.findings.take(1), hiddenFindings = UiFixtures.deep.findings.drop(1)))
    }
    @Test fun findingsMore() = compose.render("findings-more", look) {
        val one = UiFixtures.advice.advice[2]
        val week = (1..7).map { one.copy(advice = one.advice.copy(subject = "org.example.app$it"), name = "App $it") }
        Findings(UiFixtures.noFindings.copy(advice = week))
    }
    @Test fun findingsAllHidden() = compose.render("findings-all-hidden", look) {
        Findings(UiFixtures.noFindings.copy(hiddenFindings = UiFixtures.deep.findings))
    }
    @Test fun batteryUnclear() = compose.render("battery-unclear", look) { Battery(UiFixtures.halfCounted) }
    @Test fun findingsOpen() = compose.render("findings-open", look) { Findings(UiFixtures.deep) }
    @Test fun findingsAdvice() = compose.render("findings-advice", look) { Findings(UiFixtures.advice) }
    @Test fun findingsAdviceMissing() = compose.render("findings-advice-missing", look) { Findings(UiFixtures.adviceMissing) }
    @Test fun findingsFollowed() = compose.render("findings-followed", look) {
        Findings(UiFixtures.advice.copy(findings = emptyList(), advice = emptyList()))
    }
    @Test fun adviceSheet() = compose.render("advice-sheet", look) { AdviceSheetOf(0) }
    @Test fun adviceSheetWeek() = compose.render("advice-sheet-week", look) { AdviceSheetOf(2) }
    @Test fun adviceSheetRestrict() = compose.render("advice-sheet-restrict", look) { AdviceSheetOf(UiFixtures.restrict) }
    @Test fun adviceSheetChange() = compose.render("advice-sheet-change", look) { AdviceSheetOf(UiFixtures.restrict, canChange = true) }
    @Test fun adviceSheetStopThenRestrict() = compose.render("advice-sheet-later", look) {
        AdviceSheetOf(UiFixtures.advice.advice[0], canChange = true)
    }
    @Test fun findingsChanges() = compose.render("findings-changes", look) {
        Findings(UiFixtures.changed.copy(findings = emptyList(), advice = emptyList()))
    }
    @Test fun findingsChangesUnclear() = compose.render("findings-changes-unclear", look) {
        Findings(UiFixtures.changedUnclear.copy(findings = emptyList(), advice = emptyList()))
    }
    @Test fun adviceSheetLong() = compose.render("advice-sheet-long", look) { AdviceSheetOf(3) }
    @Test fun findingsFollowedSheet() = compose.render("findings-followed-sheet", look) {
        Sheet { FollowedSheet(UiFixtures.advice.followed[0], Format(LocalContext.current), {}, {}) }
    }
    @Test fun findingsTips() = compose.render("findings-tips", look) { Findings(UiFixtures.tips) }
    @Test fun findingsTipsAlone() = compose.render("findings-tips-alone", look) { Findings(UiFixtures.tipsAlone) }
    @Test fun findingsTipResults() = compose.render("findings-tip-results", look) { Findings(UiFixtures.tipResults) }
    @Test fun tipSheet() = compose.render("tip-sheet", look) { TipSheetOf(0) }
    @Test fun tipSheetRefresh() = compose.render("tip-sheet-refresh", look) { TipSheetOf(1) }
    @Test fun tipSheetUnproven() = compose.render("tip-sheet-unproven", look) { TipSheetOf(3) }
    @Test fun findingsNone() = compose.render("findings-none", look) { Findings(UiFixtures.noFindings) }
    @Test fun findingsFine() = compose.render("findings-fine", look) { Findings(UiFixtures.fineFindings) }
    @Test fun batteryDeep() = compose.render("battery-deep", look) { Battery(UiFixtures.deep) }
    @Test fun batteryEnterCapacity() = compose.render("battery-enter-capacity", look) { Battery(UiFixtures.noCapacityWhenNew) }
    @Test fun settingsDeep() = compose.render("settings-deep", look) { Settings(UiFixtures.deep) }
    @Test fun settingsBasic() = compose.render("settings-basic", look) { Settings(UiFixtures.basic) }
    @Test fun sheetCell() = compose.render("sheet-cell", look) { Sheet { LaneSheetContent(UiFixtures.deep, LaneKind.CELL) {} } }
    @Test fun sheetCpuSelected() = compose.render("sheet-cpu-selected", look) { Sheet { LaneSheetContent(UiFixtures.deepSelected, LaneKind.CPU) {} } }
    @Test fun sheetLevel() = compose.render("sheet-level", look) { Sheet { LaneSheetContent(UiFixtures.deep, null) {} } }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = Matrix.map { arrayOf<Any>(it) }
    }
}
