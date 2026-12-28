// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.change

import android.database.sqlite.SQLiteException
import de.wg.metron.Debug
import de.wg.metron.core.advice.Setting
import de.wg.metron.core.advice.SettingState
import de.wg.metron.data.ChangeProblem
import de.wg.metron.data.LiveReader
import de.wg.metron.data.SettingControl
import de.wg.metron.data.SettingReading
import de.wg.metron.store.ChangeDao
import de.wg.metron.store.ReactionEntity
import de.wg.metron.store.SettingChangeEntity
import de.wg.metron.store.SnapshotRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** What came of a change or of taking one back. */
sealed interface ChangeResult {
    data class Done(val state: SettingState) : ChangeResult
    /** The setting was already as wanted; nothing was run. */
    data class Already(val state: SettingState) : ChangeResult
    /** The app is gone, and its settings with it. */
    data object Gone : ChangeResult
    data class Failed(val problem: ChangeProblem) : ChangeResult
}

/** Changes a setting and takes it back. Every change has its row before the first command runs. */
class SettingChanges(
    private val repository: SnapshotRepository, private val control: SettingControl, private val clock: () -> Long,
) {
    suspend fun read(setting: Setting, packageName: String): SettingReading = control.read(setting, packageName)

    /** The other apps a change of [packageName]'s background data hits too. */
    fun sharing(packageName: String): List<String> = control.sharing(packageName)

    /** Restricts [setting] for one app; only the kind of setting and of outcome go into the debug log, never the app. */
    suspend fun restrict(setting: Setting, packageName: String, reaction: ReactionEntity): ChangeResult =
        restrictNow(setting, packageName, reaction).also { note("setting.restrict", setting.name, it) }

    suspend fun takeBack(id: Long): ChangeResult = takeBackNow(id).also { note("setting.take_back", null, it) }

    private fun note(event: String, setting: String?, result: ChangeResult) {
        val outcome = if (result is ChangeResult.Failed) result.problem.name else result.javaClass.simpleName
        Debug.log.info("change", event, "setting" to setting, "result" to outcome)
    }

    private suspend fun restrictNow(setting: Setting, packageName: String, reaction: ReactionEntity): ChangeResult {
        val now = when (val reading = control.read(setting, packageName)) {
            is SettingReading.Unknown ->
                return if (reading.problem == ChangeProblem.NOT_INSTALLED) ChangeResult.Gone else ChangeResult.Failed(reading.problem)
            is SettingReading.Known -> {
                if (reading.state == SettingState.RESTRICTED && !reading.settled) return ChangeResult.Failed(ChangeProblem.UNCLEAR)
                reading.state
            }
        }
        val before: SettingState
        val id = try {
            // A change that broke off may have run in part: only its row still knows how the setting was at first.
            val unfinished = repository.changes.observeOpen().first()
                .firstOrNull { it.setting == setting.name && it.packageName == packageName && it.stateAfter != it.stateWanted }
            if (now == SettingState.RESTRICTED) {
                unfinished ?: return ChangeResult.Already(now)
                repository.finishChange(unfinished.id, now.name, reaction)
                return ChangeResult.Done(now)
            }
            before = SettingState.entries.firstOrNull { it.name == unfinished?.stateBefore } ?: now
            repository.startChange(
                SettingChangeEntity(
                    setting = setting.name, packageName = packageName, atMs = clock(), stateBefore = before.name,
                    stateWanted = SettingState.RESTRICTED.name,
                ),
            )
        } catch (_: SQLiteException) {
            return ChangeResult.Failed(ChangeProblem.NOT_STARTED)
        }
        // Once a command ran, the change is seen through, also when the screen is left.
        return withContext(NonCancellable) {
            try {
                apply(id, setting, packageName, before, reaction)
            } catch (_: SQLiteException) {
                ChangeResult.Failed(ChangeProblem.NOT_SAVED)
            }
        }
    }

    private suspend fun apply(
        id: Long, setting: Setting, packageName: String, before: SettingState, reaction: ReactionEntity,
    ): ChangeResult {
        val after = control.set(setting, packageName, SettingState.RESTRICTED)
        if (after == SettingReading.Known(SettingState.RESTRICTED, settled = true)) {
            repository.finishChange(id, SettingState.RESTRICTED.name, reaction)
            return ChangeResult.Done(SettingState.RESTRICTED)
        }
        // Refused before any command: there is nothing to take back.
        val refused = (after as? SettingReading.Unknown)?.problem
        if (refused == ChangeProblem.PROTECTED || refused == ChangeProblem.NOT_INSTALLED) {
            repository.closeChange(id, ChangeDao.FAILED)
            return ChangeResult.Failed(refused)
        }
        val back = control.set(setting, packageName, before)
        if (back == SettingReading.Known(before, settled = true)) {
            repository.closeChange(id, ChangeDao.FAILED)
            val lost = refused == ChangeProblem.NO_SHIZUKU
            return ChangeResult.Failed(if (lost) ChangeProblem.NO_SHIZUKU else ChangeProblem.NOT_KEPT)
        }
        // The row stays open, so that the person sees it and can take it back.
        repository.finishChange(id, (back as? SettingReading.Known)?.state?.name, null)
        val unread = back is SettingReading.Unknown
        return ChangeResult.Failed(if (unread) ChangeProblem.INTERRUPTED else ChangeProblem.NOT_TAKEN_BACK)
    }

    private suspend fun takeBackNow(id: Long): ChangeResult {
        val row = repository.changes.byId(id)?.takeIf { it.undoneMs == null } ?: return ChangeResult.Gone
        val setting = Setting.entries.firstOrNull { it.name == row.setting }
        val before = SettingState.entries.firstOrNull { it.name == row.stateBefore }
        if (setting == null || before == null) return ChangeResult.Failed(ChangeProblem.UNCLEAR)
        val reading = control.read(setting, row.packageName)
        if (reading is SettingReading.Unknown) {
            when (reading.problem) {
                ChangeProblem.NOT_INSTALLED -> {
                    repository.closeChange(id, ChangeDao.GONE)
                    return ChangeResult.Gone
                }
                ChangeProblem.UNCLEAR -> {}
                else -> return ChangeResult.Failed(reading.problem)
            }
        }
        if (reading == SettingReading.Known(before, settled = true)) {
            repository.closeChange(id, ChangeDao.BY_HAND)
            return ChangeResult.Already(before)
        }
        return withContext(NonCancellable) {
            val after = control.set(setting, row.packageName, before)
            if (after == SettingReading.Known(before, settled = true)) {
                repository.closeChange(id, ChangeDao.TAKEN_BACK)
                ChangeResult.Done(before)
            } else if (after is SettingReading.Unknown) {
                ChangeResult.Failed(ChangeProblem.INTERRUPTED)
            } else {
                ChangeResult.Failed(ChangeProblem.NOT_TAKEN_BACK)
            }
        }
    }

    /** The person set it back in Android's settings. */
    suspend fun tookBackByHand(id: Long) = repository.closeChange(id, ChangeDao.BY_HAND)

    /**
     * Closes the restrictions the person lifted in Android's settings without saying so. Only a change that certainly
     * took hold is looked at, and only a certain answer closes it. Background data is read through Shizuku, so those
     * rows are skipped unless [withShizuku].
     */
    suspend fun endLifted(live: LiveReader, withShizuku: Boolean) {
        val restricted = SettingState.RESTRICTED.name
        repository.changes.observeOpen().first()
            .filter { it.stateWanted == restricted && it.stateAfter == restricted }
            .forEach { row ->
                val lifted = when (row.setting) {
                    Setting.BACKGROUND_USE.name -> live.backgroundRestricted(row.packageName) == false
                    Setting.BACKGROUND_DATA.name -> withShizuku &&
                        control.read(Setting.BACKGROUND_DATA, row.packageName)
                            .let { it is SettingReading.Known && it.state != SettingState.RESTRICTED }
                    else -> false
                }
                if (lifted) repository.closeChange(row.id, ChangeDao.BY_HAND)
            }
    }
}
