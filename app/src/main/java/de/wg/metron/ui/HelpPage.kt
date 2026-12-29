// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import java.text.Collator

/** A part of the guide: a heading and its paragraphs. */
private class GuideSection(@param:StringRes val title: Int, val paragraphs: List<Int>)

private val guide = listOf(
    GuideSection(R.string.guide_pages_title, listOf(R.string.guide_overview, R.string.guide_history,
        R.string.guide_findings, R.string.guide_battery)),
    GuideSection(R.string.guide_values_title, listOf(R.string.guide_values_measured, R.string.guide_values_android)),
    GuideSection(R.string.guide_limits_title, listOf(R.string.guide_limits_estimate, R.string.guide_limits_data)),
    GuideSection(R.string.guide_access_title, listOf(R.string.guide_access_intro, R.string.guide_access_basic,
        R.string.guide_access_usage, R.string.guide_access_deep)),
    GuideSection(R.string.guide_faq_title, emptyList()),
    // The answers are the texts that explain the same thing elsewhere.
    GuideSection(R.string.guide_faq_rest, listOf(R.string.info_unattributed_meaning)),
    // Without the deep values Metron counts, with them Android does, and only it leaves out the charger.
    GuideSection(R.string.guide_faq_start, listOf(R.string.info_period_meaning, R.string.guide_faq_start_deep,
        R.string.info_period_meaning_deep, R.string.info_period_charger)),
    GuideSection(R.string.guide_faq_send, listOf(R.string.guide_faq_send_answer)),
)

private val tabs = listOf(R.string.help_tab_terms, R.string.help_tab_guide, R.string.help_tab_tour)

/** Terms, guide and tour, all of it in the app and readable without the internet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpPage(onBack: () -> Unit, onTour: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.help_title)) },
                navigationIcon = {
                    IconButton(onBack) {
                        Icon(painterResource(R.drawable.ic_back), stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { inner ->
        Column(Modifier.fillMaxSize().padding(inner), horizontalAlignment = Alignment.CenterHorizontally) {
            val labels: @Composable () -> Unit = {
                tabs.forEachIndexed { index, label ->
                    Tab(tab == index, onClick = { tab = index }, modifier = Modifier.heightIn(min = 48.dp),
                        text = { Text(stringResource(label)) })
                }
            }
            // With large text the three labels no longer fit side by side: the row scrolls instead of cutting words.
            if (LocalDensity.current.fontScale > 1.3f) PrimaryScrollableTabRow(tab, edgePadding = 0.dp, tabs = labels)
            else PrimaryTabRow(tab, tabs = labels)
            val width = Modifier.widthIn(max = MaxContentWidth).fillMaxWidth()
            when (tab) {
                0 -> Terms(width)
                1 -> Guide(width)
                else -> Column(width.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    TermText(stringResource(R.string.help_tour_text), style = MaterialTheme.typography.bodyLarge)
                    Button(onTour, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.help_tour_start)) }
                }
            }
        }
    }
}

/** Every term with its explanation, sorted by name; the search looks into both. */
@Composable
private fun Terms(modifier: Modifier) {
    var search by rememberSaveable { mutableStateOf("") }
    val all = GlossaryTerm.entries.map { Triple(it, stringResource(it.title), stringResource(it.meaning)) }
    val sorted = remember(all) {
        val collator = Collator.getInstance()
        all.sortedWith { a, b -> collator.compare(a.second, b.second) }
    }
    val matcher = rememberTermMatcher()
    val wanted = search.trim()
    // A word someone read somewhere also finds its term, in whatever form it was.
    val named = matcher.find(wanted).map { it.term }.toSet()
    val shown = sorted.filter { (term, title, meaning) ->
        wanted.isEmpty() || term in named || title.contains(wanted, true) || meaning.contains(wanted, true)
    }
    Column(modifier) {
        OutlinedTextField(
            search, { search = it },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            label = { Text(stringResource(R.string.help_search)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        )
        if (shown.isEmpty()) Text(stringResource(R.string.help_search_empty), Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.bodyLarge)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(shown, key = { it.first }) { (term, title, meaning) ->
                PageCard(Modifier.fillMaxWidth()) {
                    Text(title, style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() })
                    CompositionLocalProvider(LocalShownTerms provides setOf(term)) {
                        TermText(meaning, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun Guide(modifier: Modifier) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(guide, key = { it.title }) { section ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(section.title),
                    style = if (section.paragraphs.isEmpty()) MaterialTheme.typography.titleLarge
                    else MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() })
                section.paragraphs.forEach {
                    TermText(stringResource(it), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}
