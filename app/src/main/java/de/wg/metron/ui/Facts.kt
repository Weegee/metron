// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.wg.metron.R

/** One line of a [Facts] table. */
data class Fact(
    val label: String, val value: String, val info: Explanation? = null, val color: Color? = null,
    /** Offered in place of the value, which is then unused. */
    val action: Action? = null,
    /** Opens the page behind the row, which then ends in an arrow. */
    val open: (() -> Unit)? = null,
    /** What the label means, written out under label and value. */
    val note: String? = null,
)

/** Something a row or a sheet offers to do. */
data class Action(val label: String, val run: () -> Unit)

/**
 * Label on the left, value on the right, a thin line between rows; under large fonts the value goes below the label,
 * where neither breaks inside a word, and so does an action. A row with an explanation ends in an (i); the values of the other rows keep
 * the same right edge.
 */
@Composable
fun Facts(rows: List<Fact>, modifier: Modifier = Modifier) {
    val explained = rows.any { it.info != null }
    val coloured = rows.any { it.color != null }
    val leading = rows.any { it.open != null }
    val stacked = LocalDensity.current.fontScale >= STACK_FONT_SCALE
    Column(modifier.fillMaxWidth()) {
        rows.forEachIndexed { i, fact ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val open = fact.open?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier
            // Read out as one: the name and its value. A row that opens a page is one already.
            val whole = if (fact.open != null) Modifier else Modifier.semantics(mergeDescendants = true) {}
            Row(open.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                // The meaning colour of the lanes; the label beside it says the same.
                if (coloured) Box(Modifier.padding(end = 8.dp).size(10.dp).background(fact.color ?: Color.Transparent, CircleShape))
                if (fact.action != null) {
                    Column(Modifier.weight(1f).padding(end = 8.dp, top = 10.dp)) {
                        Label(fact.label)
                        TextButton(onClick = fact.action.run, shape = MaterialTheme.shapes.extraSmall, contentPadding = PaddingValues(vertical = 8.dp)) {
                            Text(fact.action.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                } else if (stacked) {
                    Column(Modifier.weight(1f).padding(end = 8.dp, top = 10.dp, bottom = 10.dp).then(whole)) {
                        Label(fact.label, plain = fact.open != null)
                        Text(fact.value, style = MaterialTheme.typography.bodyLarge)
                        fact.note?.let { Note(it) }
                    }
                } else {
                    Column(Modifier.weight(1f).then(whole).padding(vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Label(fact.label, Modifier.weight(1f).padding(end = 16.dp), plain = fact.open != null)
                            Text(fact.value, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.End,
                                modifier = Modifier.weight(1f))
                        }
                        fact.note?.let { Note(it) }
                    }
                }
                when {
                    fact.info != null -> InfoButton(fact.info)
                    explained && !stacked -> Spacer(Modifier.width(48.dp))
                    fact.open != null -> Icon(painterResource(R.drawable.ic_chevron), contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp).size(20.dp))
                    leading && !stacked -> Spacer(Modifier.width(24.dp))
                }
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    TermText(text, style = MaterialTheme.typography.bodyMedium.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph),
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun Label(
    text: String, modifier: Modifier = Modifier,
    /** The label of a row that opens something: a term on it would take the tap. */
    plain: Boolean = false,
) {
    // A long word breaks at a syllable with a hyphen, not wherever the line happens to end.
    val style = MaterialTheme.typography.bodyLarge.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph)
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    if (plain) Text(text, style = style, color = color, modifier = modifier)
    else TermText(text, style = style, color = color, modifier = modifier)
}

/** From this font scale on, label and value no longer fit side by side. */
internal const val STACK_FONT_SCALE = 1.5f

/**
 * With a large font a long word no longer fits its line: it is then split at a syllable with a hyphen rather than
 * anywhere.
 */
@Composable
internal fun TextStyle.splitByRule(): TextStyle =
    if (LocalDensity.current.fontScale < LARGE_FONT) this else copy(hyphens = Hyphens.Auto)

private const val LARGE_FONT = 1.5f

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
        modifier = modifier.semantics { heading() })
}
