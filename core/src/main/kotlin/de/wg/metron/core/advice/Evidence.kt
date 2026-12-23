// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.core.advice

import de.wg.metron.core.analysis.FindingKind

/** Whether a measurement shows how much a recommendation saves. */
enum class Proof { NOT_PROVEN, PROVEN }

/** What is known about the saving. [source] is where a proven one was published. */
data class Evidence(val proof: Proof, val source: String? = null) {
    init {
        require(proof != Proof.PROVEN || !source.isNullOrBlank()) { "a proven saving names its source" }
    }

    companion object {
        val NOT_PROVEN = Evidence(Proof.NOT_PROVEN)
    }
}

/** What a recommendation asks the person to do. Every kind states its [evidence]; docs/findings.md explains it. */
enum class AdviceKind(val evidence: Evidence) {
    STOP(Evidence.NOT_PROVEN),
    END_SERVICE(Evidence.NOT_PROVEN),
    LOCATION(Evidence.NOT_PROVEN),
    DATA_OFF(Evidence.NOT_PROVEN),
    RESTRICT(Evidence.NOT_PROVEN),
    WIFI_CALLING(Evidence.NOT_PROVEN),
    NETWORK(Evidence.NOT_PROVEN),
    UNINSTALL(Evidence.NOT_PROVEN),
    OPTIMISE(Evidence.NOT_PROVEN),
}

val Advice.kind: AdviceKind
    get() = when (rule) {
        Rule.UNUSED -> AdviceKind.UNINSTALL
        Rule.UNRESTRICTED -> AdviceKind.OPTIMISE
        else -> kindOf(cause)
    }

/**
 * The action that [rule] asked for when it named [metric]; null where only its cause can tell, which is not kept.
 * As [Advice.kind], for what is left of a recommendation once it was answered.
 */
fun kindOf(rule: Rule, metric: Metric): AdviceKind? = when (rule) {
    Rule.UNUSED -> AdviceKind.UNINSTALL
    Rule.UNRESTRICTED -> AdviceKind.OPTIMISE
    Rule.MORE_POWER, Rule.MORE_DATA -> null
    Rule.FINDING, Rule.OFTEN_OVER, Rule.MORE_BACKGROUND, Rule.ALWAYS_BACKGROUND, Rule.WEAK_SIGNAL -> kindOf(metric)
}

/** The action that answers a finding of this kind. */
val FindingKind.action: AdviceKind get() = kindOf(AdviceRules.metricOf(this))

internal fun kindOf(cause: Metric): AdviceKind = when (cause) {
    Metric.CPU, Metric.WAKELOCK -> AdviceKind.STOP
    Metric.SERVICE -> AdviceKind.END_SERVICE
    Metric.GPS -> AdviceKind.LOCATION
    Metric.BACKGROUND_DATA -> AdviceKind.DATA_OFF
    Metric.WAKEUPS, Metric.JOBS, Metric.WIFI_SCANS, Metric.POWER, Metric.POWER_SHARE -> AdviceKind.RESTRICT
    Metric.WEAK_SIGNAL -> AdviceKind.WIFI_CALLING
    Metric.RADIO -> AdviceKind.NETWORK
}
