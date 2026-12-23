// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.advice

/** What the days after an action show. A smaller value does not mean that the action is the reason. */
sealed interface FollowResult {
    /** Per hour, or a share. */
    val before: Double

    data class Measuring(override val before: Double, val days: Int, val needed: Int) : FollowResult
    /** [days]: the valid days behind [after]; below [AdviceLimits.FOLLOW_FULL_DAYS] the result can still change. */
    data class Less(override val before: Double, val after: Double, val days: Int) : FollowResult
    data class Same(override val before: Double, val after: Double, val days: Int) : FollowResult
}

object FollowUp {
    /** [ratesAfter] are the daily rates of the valid days after the day of the action. */
    fun judge(before: Double, ratesAfter: List<Double>): FollowResult {
        if (ratesAfter.size < AdviceLimits.FOLLOW_DAYS) {
            return FollowResult.Measuring(before, ratesAfter.size, AdviceLimits.FOLLOW_DAYS)
        }
        val after = AdviceRules.median(ratesAfter)
        val days = ratesAfter.size
        return if (after <= AdviceLimits.HELPED * before) FollowResult.Less(before, after, days)
        else FollowResult.Same(before, after, days)
    }
}
