// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.setup

import android.content.pm.PackageManager
import android.os.Build
import android.os.UserManager
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import de.wg.metron.MetronApp
import de.wg.metron.data.AccessDetector
import de.wg.metron.data.GrantResult
import de.wg.metron.data.SelfGrant
import de.wg.metron.data.shell.PrivilegeChecker
import de.wg.metron.data.shell.ShizukuBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

enum class Unlocking { NO, ASKING_SHIZUKU, CONFIRM, WORKING }

data class SetupUi(
    val loading: Boolean = true,
    val phone: PhoneSetup? = null,
    val mainUser: Boolean = true,
    val brand: Brand = Brand.OTHER,
    val sdk: Int = 0,
    /** The step the screen shows, and the one ticked off since the last look. */
    val step: SetupStep? = null,
    val justDone: SetupStep? = null,
    val unlocking: Unlocking = Unlocking.NO,
    val problem: GrantResult? = null,
    val deniedForGood: Boolean = false,
)

/** What the setup needs from Shizuku; tests stand in for it. */
interface SetupShizuku {
    val running: Flow<Boolean>

    /** Asks for the permission and carries the answer, a refusal too. Only after a tap. */
    fun request(): Flow<Boolean>

    fun deniedForGood(): Boolean
}

class BridgeSetupShizuku(private val bridge: ShizukuBridge) : SetupShizuku {
    override val running: Flow<Boolean>
        get() {
            bridge.warmUp()
            return bridge.running
        }

    /** The bridge's flow holds a state, so a refusal leaves it as it was; the answer itself comes from Shizuku. */
    override fun request(): Flow<Boolean> = callbackFlow {
        val listener = Shizuku.OnRequestPermissionResultListener { code, result ->
            if (code == ShizukuBridge.PERMISSION_REQUEST_CODE) trySend(result == PackageManager.PERMISSION_GRANTED)
        }
        Shizuku.addRequestPermissionResultListener(listener)
        bridge.requestPermission()
        awaitClose { Shizuku.removeRequestPermissionResultListener(listener) }
    }

    override fun deniedForGood(): Boolean = bridge.isPermanentlyDenied()
}

/**
 * Where the setup stands. Nothing runs on a timer: the phone is read when the screen asks and when Shizuku starts or
 * stops while the screen is visible. The goal lives in the SavedStateHandle, so it survives the end of the process.
 */
class SetupViewModel(
    private val detector: AccessDetector,
    private val shizuku: SetupShizuku,
    private val switches: () -> Switches,
    private val memory: SetupMemory,
    private val grant: SelfGrant,
    private val notice: SetupNotice,
    mainUser: Boolean,
    brand: Brand,
    sdk: Int,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private val _ui = MutableStateFlow(SetupUi(mainUser = mainUser, brand = brand, sdk = sdk))
    val ui: StateFlow<SetupUi> = _ui.asStateFlow()

    private var goal: SetupGoal
        get() = saved.get<String>(KEY_GOAL)?.let(SetupGoal::valueOf) ?: SetupGoal.SEE
        set(value) {
            saved[KEY_GOAL] = value.name
        }

    /** The step of the last look, to tell which one got done since. */
    private var last: SetupStep? = null
    private var asking: Job? = null
    private val reading = Mutex()

    fun start(goal: SetupGoal) {
        this.goal = goal
        last = null
        // The step for the new goal at once: the one for the old goal must not flash up.
        _ui.update { it.copy(step = it.phone?.next(goal), justDone = null, problem = null, deniedForGood = false) }
        check()
    }

    fun check() {
        viewModelScope.launch { read() }
    }

    /** Collected by the screen while it is visible: Shizuku starting or stopping changes the step. */
    fun watch(): Flow<Unit> = shizuku.running.map { read() }

    fun showSteps() = notice.show()

    fun hideSteps() = notice.cancel()

    /** True once: the moment to ask for the permission to post the steps as a notification. */
    fun askForNotice(): Boolean {
        if (memory.noticeAsked) return false
        memory.noticeAsked = true
        return true
    }

    fun confirm(step: SetupStep) {
        memory.confirm(step)
        check()
    }

    fun pairAgain() {
        memory.forget(SetupStep.PAIR)
        check()
    }

    fun unlock() {
        if (_ui.value.unlocking != Unlocking.NO) return
        _ui.update { it.copy(problem = null, deniedForGood = false) }
        if (_ui.value.phone?.access?.shizukuPermitted == true) allowed() else ask()
    }

    fun confirmUnlock() {
        if (_ui.value.unlocking != Unlocking.CONFIRM) return
        _ui.update { it.copy(unlocking = Unlocking.WORKING) }
        viewModelScope.launch {
            val result = grant.grant()
            if (result == GrantResult.DONE) read()
            _ui.update { it.copy(unlocking = Unlocking.NO, problem = result.takeIf { r -> r != GrantResult.DONE }) }
        }
    }

    fun dismissUnlock() {
        // A running grant cannot be called off.
        if (_ui.value.unlocking == Unlocking.WORKING) return
        asking?.cancel()
        _ui.update { it.copy(unlocking = Unlocking.NO) }
    }

    private fun ask() {
        asking?.cancel()
        _ui.update { it.copy(unlocking = Unlocking.ASKING_SHIZUKU) }
        asking = viewModelScope.launch {
            if (shizuku.request().first()) {
                allowed()
            } else {
                _ui.update {
                    it.copy(unlocking = Unlocking.NO, problem = GrantResult.NOT_ALLOWED, deniedForGood = shizuku.deniedForGood())
                }
            }
        }
    }

    /** Shizuku lets Metron in: to see, the person confirms the grant next; to change, that was all. */
    private fun allowed() {
        val next = if (goal == SetupGoal.SEE) Unlocking.CONFIRM else Unlocking.NO
        _ui.update { it.copy(unlocking = next, problem = null, deniedForGood = false) }
        if (goal == SetupGoal.CHANGE) check()
    }

    private suspend fun read() = reading.withLock {
        val asked = _ui.value.unlocking == Unlocking.ASKING_SHIZUKU
        val (access, found) = withContext(Dispatchers.IO) { detector.current() to switches() }
        if (!access.shizukuInstalled) memory.forget(SetupStep.PAIR)
        val goal = goal
        val phone = PhoneSetup(access, found, memory.confirmed)
        val step = phone.next(goal)
        val ticked = last?.takeIf { phone.isDone(it, goal) }
        last = step
        if (phone.isDone(SetupStep.PAIR, goal)) notice.cancel()
        _ui.update {
            val solved = step == null || (it.problem == GrantResult.NOT_ALLOWED && access.shizukuPermitted)
            it.copy(
                loading = false,
                phone = phone,
                step = step,
                justDone = ticked ?: it.justDone?.takeIf { done -> phone.isDone(done, goal) },
                problem = it.problem.takeUnless { solved },
                deniedForGood = it.deniedForGood && !solved,
            )
        }
        // An answer that never comes must not leave the button waiting; a late one still counts.
        if (asked && _ui.value.unlocking == Unlocking.ASKING_SHIZUKU) {
            if (access.shizukuPermitted) {
                asking?.cancel()
                // Not through allowed(): this read already has what a change needs.
                _ui.update { it.copy(unlocking = if (goal == SetupGoal.SEE) Unlocking.CONFIRM else Unlocking.NO) }
            } else {
                _ui.update { it.copy(unlocking = Unlocking.NO) }
            }
        }
    }

    companion object {
        private const val KEY_GOAL = "setupGoal"

        val Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MetronApp
                // Binds only with the grant after a tap.
                val shizuku = ShizukuBridge(app)
                val mainUser = app.getSystemService(UserManager::class.java).isSystemUser
                SetupViewModel(
                    detector = AccessDetector(app, shizuku),
                    shizuku = BridgeSetupShizuku(shizuku),
                    switches = { readSwitches(app.contentResolver) },
                    memory = SetupMemory(app),
                    grant = SelfGrant(
                        held = { PrivilegeChecker.hasAllGrants(app) },
                        mainUser = mainUser,
                        shell = { command, target -> shizuku.run(command, target) },
                    ),
                    notice = AndroidSetupNotice(app),
                    mainUser = mainUser,
                    brand = Brand.of(Build.MANUFACTURER),
                    sdk = Build.VERSION.SDK_INT,
                    saved = createSavedStateHandle(),
                )
            }
        }
    }
}
