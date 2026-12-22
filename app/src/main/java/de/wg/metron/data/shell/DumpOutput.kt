// SPDX-License-Identifier: GPL-3.0-only
// Adapted from BatStats (https://github.com/mlm-games/batstats), file app/src/main/java/app/batstats/battery/util/DumpOutput.kt at commit 75f9b62,
// licensed GPL-3.0. Changes for Metron: package, failure kinds instead of texts, marker "Security exception"
// (seen on GrapheneOS without INTERACT_ACROSS_USERS, device probe of plan 003).
package de.wg.metron.data.shell

import de.wg.metron.data.DumpFailure

/**
 * Rejects dumps that look plausible but are not. Markers are the ones dumpsys itself emits on
 * stderr, plus the security text services print when a permission check fails.
 */
object DumpOutput {
    fun failure(raw: String): DumpFailure? {
        for (line in raw.lineSequence()) {
            val value = line.trimStart()
            when {
                value.startsWith("Permission Denial", true) ||
                    value.startsWith("java.lang.SecurityException") ||
                    value.startsWith("Security exception:", true) -> return DumpFailure.REFUSED
                value.startsWith("Can't find service:", true) -> return DumpFailure.SERVICE_ERROR
                value.startsWith("Error with service '", true) ||
                    value.startsWith("Failed to create pipe to dump service info", true) ||
                    value.startsWith("Error in poll while dumping service", true) ||
                    value.startsWith("Failed to read while dumping service", true) ||
                    value.startsWith("Failed to write while dumping service", true) -> return DumpFailure.SERVICE_ERROR
                value.startsWith("***") && value.contains("DUMP TIMEOUT") -> return DumpFailure.SERVICE_ERROR
                // Pre-Android-14 dumpsys wording.
                value.startsWith("Error dumping service info", true) -> return DumpFailure.SERVICE_ERROR
            }
        }
        return null
    }
}
