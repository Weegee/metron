// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.setup

import android.app.Application
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.data.AccessDetector
import de.wg.metron.data.AccessState
import de.wg.metron.data.GrantResult
import de.wg.metron.data.SelfGrant
import de.wg.metron.data.shell.CommandId
import de.wg.metron.data.shell.ShizukuBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.receiveAsFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The steps in order, the answers of Shizuku and of the grant, and what survives a new view model. */
@RunWith(RobolectricTestRunner::class)
class SetupViewModelTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val nothing = AccessState(false, false, false, false, false, false, false)
    private val running = nothing.copy(shizukuInstalled = true, shizukuRunning = true)
    private val permitted = running.copy(shizukuPermitted = true)
    private val granted = permitted.copy(usageAccess = true, dumpGranted = true, batteryStatsGranted = true, crossUserGranted = true)

    @Volatile
    private var access = nothing

    @Volatile
    private var switches = Switches(options = false, usb = false, wifi = false)

    private var held = false
    private val commands = mutableListOf<CommandId>()
    private var answer: ShizukuBridge.RunResult = ShizukuBridge.RunResult.Success("")
    /** Whether the commands give Metron its rights. */
    private var works = true

    private val shizuku = object : SetupShizuku {
        override val running = MutableStateFlow(false)
        var answers = Channel<Boolean>(Channel.UNLIMITED)
        var requests = 0
        var forGood = false

        override fun request(): Flow<Boolean> {
            requests++
            answers = Channel(Channel.UNLIMITED)
            return answers.receiveAsFlow()
        }

        override fun deniedForGood() = forGood
    }

    private var cancelled = 0
    private val notice = object : SetupNotice {
        override fun show() = Unit

        override fun cancel() {
            cancelled++
        }
    }

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle(), mainUser: Boolean = true): SetupViewModel {
        val detector = object : AccessDetector(context) {
            override fun current() = access
        }
        val grant = SelfGrant({ held }, mainUser) { command, _ ->
            commands += command
            if (works && command == CommandId.GRANTS.last()) {
                held = true
                access = granted
            }
            answer
        }
        return SetupViewModel(detector, shizuku, { switches }, SetupMemory(context), grant, notice, mainUser, Brand.OTHER, 37, saved)
    }

    /** Lets the main looper and the IO dispatcher run until [done], then checks it. */
    private fun await(done: () -> Boolean) {
        val end = System.currentTimeMillis() + 3_000
        while (!done() && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertTrue(done())
    }

    private fun SetupViewModel.look(now: AccessState, step: SetupStep?) {
        access = now
        check()
        await { !ui.value.loading && ui.value.phone?.access == now && ui.value.step == step }
    }

    /** At the step that unlocks, with Shizuku running and not yet allowing Metron. */
    private fun atUnlock(mainUser: Boolean = true): SetupViewModel = viewModel(mainUser = mainUser).also {
        it.look(running, SetupStep.UNLOCK)
    }

    private fun SetupViewModel.allow() {
        unlock()
        access = permitted
        shizuku.answers.trySend(true)
        await { ui.value.unlocking == Unlocking.CONFIRM }
    }

    @Test
    fun theStepsRunInOrderUntilDone() {
        val vm = viewModel()
        vm.start(SetupGoal.SEE)
        await { vm.ui.value.step == SetupStep.INSTALL }
        assertNull(vm.ui.value.justDone)
        val installed = nothing.copy(shizukuInstalled = true)
        vm.look(installed, SetupStep.OPTIONS)
        assertEquals(SetupStep.INSTALL, vm.ui.value.justDone)
        switches = Switches(options = true, usb = false, wifi = false)
        vm.check()
        await { vm.ui.value.step == SetupStep.DEBUGGING }
        assertEquals(SetupStep.OPTIONS, vm.ui.value.justDone)
        switches = Switches(options = true, usb = true, wifi = true)
        vm.check()
        await { vm.ui.value.step == SetupStep.PAIR }
        vm.confirm(SetupStep.PAIR)
        await { vm.ui.value.step == SetupStep.START }
        assertEquals(SetupStep.PAIR, vm.ui.value.justDone)
        vm.look(running, SetupStep.UNLOCK)
        assertEquals(SetupStep.START, vm.ui.value.justDone)
        vm.allow()
        vm.confirmUnlock()
        await { vm.ui.value.unlocking == Unlocking.NO && vm.ui.value.step == null }
        assertEquals(SetupStep.UNLOCK, vm.ui.value.justDone)
        assertNull(vm.ui.value.problem)
        assertEquals(CommandId.GRANTS.toList(), commands)
    }

    @Test
    fun toChangeThePermissionIsEnough() {
        val vm = viewModel()
        vm.start(SetupGoal.CHANGE)
        vm.look(running, SetupStep.UNLOCK)
        vm.unlock()
        assertEquals(Unlocking.ASKING_SHIZUKU, vm.ui.value.unlocking)
        access = permitted
        shizuku.answers.trySend(true)
        await { vm.ui.value.step == null && vm.ui.value.unlocking == Unlocking.NO }
        assertTrue(commands.isEmpty())
    }

    @Test
    fun aRefusalCanBeTriedAgain() {
        val vm = atUnlock()
        shizuku.forGood = true
        vm.unlock()
        shizuku.answers.trySend(false)
        await { vm.ui.value.problem == GrantResult.NOT_ALLOWED }
        assertEquals(Unlocking.NO, vm.ui.value.unlocking)
        assertTrue(vm.ui.value.deniedForGood)
        vm.unlock()
        assertNull(vm.ui.value.problem)
        assertEquals(Unlocking.ASKING_SHIZUKU, vm.ui.value.unlocking)
        access = permitted
        shizuku.answers.trySend(true)
        await { vm.ui.value.unlocking == Unlocking.CONFIRM }
        assertEquals(2, shizuku.requests)
    }

    @Test
    fun anAnswerThatNeverComesEndsOnReturn() {
        val vm = atUnlock()
        vm.unlock()
        vm.check()
        await { vm.ui.value.unlocking == Unlocking.NO }
        // A late refusal still counts.
        shizuku.answers.trySend(false)
        await { vm.ui.value.problem == GrantResult.NOT_ALLOWED }
    }

    @Test
    fun aPermissionFoundOnReturnCountsAsTheAnswer() {
        val vm = atUnlock()
        vm.unlock()
        access = permitted
        vm.check()
        await { vm.ui.value.unlocking == Unlocking.CONFIRM }
    }

    @Test
    fun callingTheQuestionOffRunsNoCommand() {
        val vm = atUnlock()
        vm.allow()
        vm.dismissUnlock()
        vm.confirmUnlock()
        await { vm.ui.value.unlocking == Unlocking.NO }
        assertTrue(commands.isEmpty())
    }

    @Test
    fun everyResultOfTheGrantShows() {
        fun resultOf(result: ShizukuBridge.RunResult, mainUser: Boolean = true): GrantResult? {
            answer = result
            works = false
            commands.clear()
            val vm = atUnlock(mainUser)
            vm.allow()
            vm.confirmUnlock()
            await { vm.ui.value.unlocking == Unlocking.NO }
            return vm.ui.value.problem
        }
        fun error(reason: ShizukuBridge.Failure) = ShizukuBridge.RunResult.Error("test", reason)
        val success = ShizukuBridge.RunResult.Success("")
        assertEquals(GrantResult.NO_SHIZUKU, resultOf(error(ShizukuBridge.Failure.NOT_RUNNING)))
        assertEquals(GrantResult.NOT_ALLOWED, resultOf(error(ShizukuBridge.Failure.NO_PERMISSION)))
        assertEquals(GrantResult.UNCLEAR, resultOf(error(ShizukuBridge.Failure.TIMEOUT)))
        assertEquals(GrantResult.REFUSED, resultOf(success))
        assertEquals(GrantResult.OTHER_USER, resultOf(success, mainUser = false))
    }

    @Test
    fun tappingTwiceGrantsOnce() {
        val vm = atUnlock()
        vm.unlock()
        vm.unlock()
        assertEquals(1, shizuku.requests)
        access = permitted
        shizuku.answers.trySend(true)
        await { vm.ui.value.unlocking == Unlocking.CONFIRM }
        vm.confirmUnlock()
        vm.confirmUnlock()
        await { vm.ui.value.unlocking == Unlocking.NO }
        assertEquals(CommandId.GRANTS.size, commands.size)
    }

    @Test
    fun theGoalSurvivesANewViewModel() {
        val saved = SavedStateHandle()
        viewModel(saved).start(SetupGoal.CHANGE)
        // To see, this phone would still be at the step that unlocks.
        viewModel(saved).look(permitted, null)
    }

    @Test
    fun confirmingThePairingTakesTheNoticeAway() {
        switches = Switches(options = true, usb = true, wifi = true)
        val vm = viewModel()
        vm.look(nothing.copy(shizukuInstalled = true), SetupStep.PAIR)
        assertEquals(0, cancelled)
        vm.confirm(SetupStep.PAIR)
        await { vm.ui.value.step == SetupStep.START }
        assertEquals(1, cancelled)
        vm.pairAgain()
        await { vm.ui.value.step == SetupStep.PAIR }
        vm.confirm(SetupStep.PAIR)
        await { vm.ui.value.step == SetupStep.START }
        // Without Shizuku the pairing is gone too.
        vm.look(nothing, SetupStep.INSTALL)
        assertTrue(SetupStep.PAIR !in SetupMemory(context).confirmed)
    }

    @Test
    fun shizukuStartingIsSeenWhileWatched() {
        val vm = viewModel()
        val screen = CoroutineScope(Dispatchers.Main)
        vm.watch().launchIn(screen)
        await { vm.ui.value.step == SetupStep.INSTALL }
        access = running
        shizuku.running.value = true
        await { vm.ui.value.step == SetupStep.UNLOCK }
        screen.cancel()
    }
}
