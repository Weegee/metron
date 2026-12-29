// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import de.wg.metron.R
import java.util.Locale

/**
 * Every term the app explains; the only list of them. [meaning] is the same string the (i) sheets and the pages show
 * where they explain the thing themselves, so there is one text per term. [forms] are the words that stand for the term
 * in a text, separated by "|", with their inflections.
 */
enum class GlossaryTerm(@param:StringRes val title: Int, @param:StringRes val meaning: Int, @param:StringRes val forms: Int) {
    UNATTRIBUTED(R.string.export_part_unattributed, R.string.info_unattributed_meaning, R.string.forms_unattributed),
    PROCESSOR(R.string.component_cpu, R.string.about_cpu, R.string.forms_cpu),
    CORE(R.string.glossary_title_core, R.string.glossary_core, R.string.forms_core),
    GRAPHICS(R.string.glossary_title_gpu, R.string.about_gpu, R.string.forms_gpu),
    AI_CHIP(R.string.glossary_title_tpu, R.string.about_tpu, R.string.forms_tpu),
    MEMORY(R.string.component_memory, R.string.about_memory, R.string.forms_memory),
    BACKGROUND(R.string.glossary_title_background, R.string.glossary_background, R.string.forms_background),
    IDLE(R.string.glossary_title_idle, R.string.about_idle, R.string.forms_idle),
    KEPT_ACTIVE(R.string.fact_wakelocks, R.string.info_wakelocks, R.string.forms_wakelock),
    WAKE_UP(R.string.fact_alarms, R.string.info_alarms, R.string.forms_alarms),
    JOBS(R.string.glossary_title_jobs, R.string.info_jobs, R.string.forms_jobs),
    SERVICE(R.string.glossary_title_service, R.string.info_service, R.string.forms_service),
    MOBILE(R.string.component_mobile_radio, R.string.about_cell, R.string.forms_cell),
    WIFI(R.string.component_wifi, R.string.about_wifi, R.string.forms_wifi),
    BLUETOOTH(R.string.component_bluetooth, R.string.about_bluetooth, R.string.forms_bluetooth),
    LOCATION(R.string.glossary_title_location, R.string.about_gnss, R.string.forms_location),
    SENSORS(R.string.component_sensors, R.string.about_sensors, R.string.forms_sensors),
    ALWAYS_ON(R.string.component_ambient_display, R.string.about_ambient, R.string.forms_ambient),
    REFRESH_RATE(R.string.glossary_title_refresh, R.string.glossary_refresh, R.string.forms_refresh),
    SCREEN_KINDS(R.string.glossary_title_screens, R.string.draws_screen, R.string.forms_screens),
    CAPACITY(R.string.glossary_title_capacity, R.string.info_capacity_meaning, R.string.forms_capacity),
    MAH(R.string.glossary_title_mah, R.string.glossary_mah, R.string.forms_mah),
    HEALTH(R.string.glossary_title_health, R.string.glossary_health, R.string.forms_health),
    CYCLE(R.string.glossary_title_cycle, R.string.info_cycles_meaning, R.string.forms_cycle),
    SYSTEM_UI(R.string.glossary_title_system_ui, R.string.about_system_ui, R.string.forms_system_ui),
    PLAY_SERVICES(R.string.glossary_title_play_services, R.string.about_play_services, R.string.forms_play_services),
    SHIZUKU(R.string.glossary_title_shizuku, R.string.setup_what_shizuku, R.string.forms_shizuku),
    DEBUGGING(R.string.glossary_title_debugging, R.string.glossary_debugging, R.string.forms_debugging),
    DEVELOPER_OPTIONS(R.string.glossary_title_developer, R.string.glossary_developer, R.string.forms_developer),
    DEBUG_LOG(R.string.debug_log_title, R.string.glossary_debug_log, R.string.forms_debug_log),
    SANDBOX(R.string.glossary_title_sandbox, R.string.glossary_sandbox, R.string.forms_sandbox),
    USER_ID(R.string.glossary_title_uid, R.string.glossary_uid, R.string.forms_uid),
    NFC(R.string.glossary_title_nfc, R.string.glossary_nfc, R.string.forms_nfc),
    VPN(R.string.glossary_title_vpn, R.string.glossary_vpn, R.string.forms_vpn),
    USB(R.string.glossary_title_usb, R.string.glossary_usb, R.string.forms_usb),
    JSON(R.string.glossary_title_json, R.string.glossary_json, R.string.forms_json),
}

/** A term found in a text, from [start] to before [end]. */
data class TermMatch(val term: GlossaryTerm, val start: Int, val end: Int)

/** Finds the terms of one language in a text. */
class TermMatcher(forms: Map<GlossaryTerm, String>) {
    private val byForm = forms.flatMap { (term, all) -> all.split('|').map { it.lowercase() to term } }.toMap()

    // Whole words only, the longest form first, so that "USB debugging" wins over "USB".
    private val regex = Regex(
        "(?<![\\p{L}\\p{N}])(" +
            byForm.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) } +
            ")(?![\\p{L}\\p{N}])",
        RegexOption.IGNORE_CASE,
    )

    /** The first place of every term in each paragraph of [text], without those in [except]. */
    fun find(text: String, except: Set<GlossaryTerm> = emptySet()): List<TermMatch> {
        val found = mutableListOf<TermMatch>()
        val seen = except.toMutableSet()
        var paragraphEnd = -1
        regex.findAll(text).forEach { match ->
            val start = match.range.first
            if (start > paragraphEnd) {
                seen.clear()
                seen.addAll(except)
                paragraphEnd = text.indexOf('\n', start).takeIf { it >= 0 } ?: text.length
            }
            val term = byForm[match.value.lowercase()] ?: return@forEach
            if (seen.add(term)) found += TermMatch(term, start, match.range.last + 1)
        }
        return found
    }

    companion object {
        private val cache = HashMap<Locale, TermMatcher>()

        fun of(resources: Resources): TermMatcher {
            // Built once per language: every text with terms asks for it.
            return synchronized(cache) {
                cache.getOrPut(resources.configuration.locales[0]) {
                    TermMatcher(GlossaryTerm.entries.associateWith { resources.getString(it.forms) })
                }
            }
        }
    }
}

@Composable
fun rememberTermMatcher(): TermMatcher {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(context, configuration) { TermMatcher.of(context.resources) }
}
