// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import de.wg.metron.data.DeepSource
import de.wg.metron.setup.PhoneSetup
import de.wg.metron.setup.SetupGoal
import de.wg.metron.setup.SetupUi
import de.wg.metron.setup.reached

/** A product name, the same in every language. */
internal const val ShizukuName = "Shizuku"

/** What Metron can show at which price, and the way to the next of it. */
@Composable
fun SetupOverview(
    ui: SetupUi,
    onBack: () -> Unit,
    onUsageAccess: () -> Unit,
    onSee: () -> Unit,
    onChange: () -> Unit,
    onComputer: () -> Unit,
) {
    val phone = ui.phone
    SetupFrame(
        title = stringResource(R.string.setup_title),
        icon = R.drawable.ic_back,
        iconLabel = R.string.action_back,
        onIcon = onBack,
        scroll = rememberScrollState(),
        spacing = 10.dp,
        footer = { if (phone != null) OverviewButtons(ui.mainUser, phone, onSee, onChange, onComputer) },
    ) {
        // Until the phone has been read, no state would be true.
        if (phone == null) return@SetupFrame
        Text(stringResource(R.string.setup_heading), style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() })
        TermText(bolded(stringResource(R.string.setup_what_shizuku), listOf(ShizukuName)),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Levels(phone, onUsageAccess)
        TermText(stringResource(R.string.setup_after), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Levels(phone: PhoneSetup, onUsageAccess: () -> Unit) {
    val usage = phone.access.usageAccess
    val source = phone.access.deepSource
    val change = phone.reached(SetupGoal.CHANGE)
    LevelCard {
        Level(R.string.setup_basic, R.string.setup_basic_text, R.string.setup_basic_state, on = true)
        HorizontalDivider()
        Level(R.string.setup_time, R.string.setup_time_text,
            if (usage) R.string.setup_on else R.string.setup_time_effort, on = usage) {
            if (!usage) {
                StartLink(onUsageAccess) { Text(stringResource(R.string.setup_time_allow)) }
            }
        }
        HorizontalDivider()
        Level(
            R.string.setup_see, R.string.setup_see_text,
            when (source) {
                DeepSource.ADB_GRANT -> R.string.setup_on_kept
                DeepSource.SHIZUKU -> R.string.setup_on_shizuku
                null -> R.string.setup_see_effort
            },
            on = source != null,
        )
        HorizontalDivider()
        Level(R.string.setup_change, R.string.setup_change_text,
            if (change) R.string.setup_on_shizuku else R.string.setup_change_effort, on = change)
    }
}

@Composable
internal fun LevelCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content)
    }
}

/** One level: the state is a symbol and words. */
@Composable
private fun Level(
    @StringRes name: Int,
    @StringRes text: Int,
    @StringRes state: Int,
    on: Boolean,
    extra: @Composable () -> Unit = {},
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(
            painterResource(if (on) R.drawable.ic_check_circle else R.drawable.ic_lock), contentDescription = null,
            tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(Modifier.weight(1f)) {
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(stringResource(name), style = MaterialTheme.typography.titleMedium)
                TermText(stringResource(text), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(state), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary)
            }
            extra()
        }
    }
}

@Composable
private fun ColumnScope.OverviewButtons(
    mainUser: Boolean,
    phone: PhoneSetup,
    onSee: () -> Unit,
    onChange: () -> Unit,
    onComputer: () -> Unit,
) {
    if (!mainUser) {
        TermText(stringResource(R.string.setup_main_user), style = MaterialTheme.typography.bodyMedium)
        return
    }
    val see = phone.reached(SetupGoal.SEE)
    if (!see) {
        // With Shizuku running, use per app already shows: the setup then only adds that it stays.
        val temporary = phone.access.deepSource == DeepSource.SHIZUKU
        MainButton(stringResource(if (temporary) R.string.setup_do_keep else R.string.setup_do_see), onSee)
        LinkButton(stringResource(R.string.setup_computer), onComputer, Modifier.fillMaxWidth())
    } else if (!phone.reached(SetupGoal.CHANGE)) {
        MainButton(stringResource(R.string.setup_do_change), onChange)
    }
}

/**
 * A header with one way out, the content, and the buttons below it where the thumb is. The content scrolls; so do the
 * buttons when large text leaves them less than their height.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SetupFrame(
    title: String,
    @DrawableRes icon: Int,
    @StringRes iconLabel: Int,
    onIcon: () -> Unit,
    scroll: ScrollState,
    spacing: Dp = 12.dp,
    snackbar: SnackbarHostState? = null,
    footer: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onClick = onIcon) { Icon(painterResource(icon), stringResource(iconLabel)) } },
            )
        },
        snackbarHost = { snackbar?.let { SnackbarHost(it) } },
    ) { inner ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(inner), contentAlignment = Alignment.TopCenter) {
            val footerMax = maxHeight * FOOTER_SHARE
            Column(Modifier.widthIn(max = MaxContentWidth).fillMaxSize()) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(spacing),
                    content = content,
                )
                Column(
                    Modifier.fillMaxWidth().heightIn(max = footerMax).verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                    content = footer,
                )
            }
        }
    }
}

/** How much of the height below the header the buttons may take before they scroll. */
private const val FOOTER_SHARE = 0.65f

@Composable
internal fun MainButton(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(text, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun LinkButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp)) { Text(text, textAlign = TextAlign.Center) }
}

/** A link that lines up with the text above it. Round corners would cut into its first letter. */
@Composable
internal fun StartLink(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    TextButton(
        onClick = onClick, modifier = modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(vertical = 8.dp), content = content,
    )
}

/** [sentence] with each of [names], the labels of buttons and rows, in bold. */
internal fun bolded(sentence: String, names: List<String>): AnnotatedString = buildAnnotatedString {
    append(sentence)
    for (name in names) {
        var at = sentence.indexOf(name)
        while (at >= 0) {
            addStyle(SpanStyle(fontWeight = FontWeight.Bold), at, at + name.length)
            at = sentence.indexOf(name, at + name.length)
        }
    }
}
