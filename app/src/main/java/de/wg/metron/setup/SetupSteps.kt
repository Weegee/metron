// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.setup

import de.wg.metron.data.AccessState
import de.wg.metron.data.DeepSource

/** The steps of the setup assistant, in the order a person goes through them. */
enum class SetupStep { INSTALL, OPTIONS, DEBUGGING, PAIR, START, UNLOCK }

/** SEE: use per app, for good. CHANGE: restrict apps from Metron, which needs a running Shizuku. */
enum class SetupGoal { SEE, CHANGE }

/** Phone makers whose settings differ from plain Android on the way there. */
enum class Brand {
    SAMSUNG, XIAOMI, OPPO, OTHER;

    companion object {
        fun of(manufacturer: String): Brand = when (manufacturer.lowercase()) {
            "samsung" -> SAMSUNG
            "xiaomi", "redmi", "poco" -> XIAOMI
            "oppo", "oneplus", "realme" -> OPPO
            else -> OTHER
        }
    }
}

/** Null: the phone does not tell, so the person confirms. */
data class Switches(val options: Boolean?, val usb: Boolean?, val wifi: Boolean?)

/** What the phone says now, and the steps the person said are done. */
data class PhoneSetup(val access: AccessState, val switches: Switches, val confirmed: Set<SetupStep>)

/** USB and wireless debugging together: off when one is off, unknown when the phone keeps one to itself. */
private val Switches.debugging: Boolean?
    get() = when {
        usb == false || wifi == false -> false
        usb == null || wifi == null -> null
        else -> true
    }

fun PhoneSetup.isDone(step: SetupStep, goal: SetupGoal): Boolean = when {
    reached(goal) -> true
    // A running Shizuku proves the steps that led to it, whatever the switches say now.
    access.shizukuRunning && step <= SetupStep.START -> true
    else -> when (step) {
        SetupStep.INSTALL -> access.shizukuInstalled
        SetupStep.OPTIONS -> switches.options ?: (step in confirmed)
        SetupStep.DEBUGGING -> switches.debugging ?: (step in confirmed)
        SetupStep.PAIR -> step in confirmed && access.shizukuInstalled
        SetupStep.START -> access.shizukuRunning
        SetupStep.UNLOCK -> reached(goal)
    }
}

fun PhoneSetup.reached(goal: SetupGoal): Boolean = when (goal) {
    SetupGoal.SEE -> access.deepSource == DeepSource.ADB_GRANT
    SetupGoal.CHANGE -> access.shizukuRunning && access.shizukuPermitted
}

/** The first step that is not done; null when the goal is reached. */
fun PhoneSetup.next(goal: SetupGoal): SetupStep? = SetupStep.entries.firstOrNull { !isDone(it, goal) }

/** True where Metron cannot look and the person says so. */
fun PhoneSetup.needsWord(step: SetupStep): Boolean = when (step) {
    SetupStep.PAIR -> true
    SetupStep.OPTIONS -> switches.options == null
    SetupStep.DEBUGGING -> switches.debugging == null
    SetupStep.INSTALL, SetupStep.START, SetupStep.UNLOCK -> false
}
