// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import de.wg.metron.R
import kotlin.math.roundToInt

/** The terms already explained where a text stands: they are not marked again. */
val LocalShownTerms = compositionLocalOf<Set<GlossaryTerm>> { emptySet() }

/** Opens the list of all terms from the explanation of one; null where there is no way there, as in the list itself. */
val LocalAllTerms = compositionLocalOf<(() -> Unit)?> { null }

@Composable
fun TermText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle = LocalTextStyle.current,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) = TermText(AnnotatedString(text), modifier, color, style, fontWeight, textAlign, maxLines, overflow)

/**
 * A text in which the terms of the glossary have a dotted line below and open their explanation. Over each of them lies
 * a button of its own, which TalkBack reads and which Android gives a target of 48 dp; what surrounds the word stays as
 * tappable as it was.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TermText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle = LocalTextStyle.current,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val matcher = rememberTermMatcher()
    val except = LocalShownTerms.current
    val matches = remember(text.text, matcher, except) { matcher.find(text.text, except) }
    if (matches.isEmpty()) {
        Text(text, modifier, color = color, style = style, fontWeight = fontWeight, textAlign = textAlign,
            maxLines = maxLines, overflow = overflow)
        return
    }
    var layout by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    var open by rememberSaveable { mutableStateOf<GlossaryTerm?>(null) }
    val line = color.takeOrElse { style.color.takeOrElse { LocalContentColor.current } }
    Box(modifier, propagateMinConstraints = true) {
        Text(text, Modifier.drawBehind {
            val result = layout ?: return@drawBehind
            val dots = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 3.dp.toPx()))
            matches.forEach { match ->
                result.lineBoxes(match).forEach {
                    drawLine(line, Offset(it.left, it.bottom - 1.dp.toPx()), Offset(it.right, it.bottom - 1.dp.toPx()),
                        strokeWidth = 1.5.dp.toPx(), pathEffect = dots)
                }
            }
        }, color = color, style = style, fontWeight = fontWeight, textAlign = textAlign, maxLines = maxLines,
            overflow = overflow, onTextLayout = { layout = it })
        Box(Modifier.matchParentSize()) {
            val result = layout ?: return@Box
            matches.forEach { match ->
                val box = result.lineBoxes(match).firstOrNull() ?: return@forEach
                val spoken = stringResource(R.string.glossary_explain, text.text.substring(match.start, match.end))
                val size = with(LocalDensity.current) { Modifier.size(box.width.toDp(), box.height.toDp()) }
                Box(
                    Modifier.offset { IntOffset(box.left.roundToInt(), box.top.roundToInt()) }.then(size)
                        .clickable(role = Role.Button) { open = match.term }
                        .semantics { contentDescription = spoken },
                )
            }
        }
    }
    val allTerms = LocalAllTerms.current
    open?.let { term ->
        ModalBottomSheet(onDismissRequest = { open = null }) {
            val label = stringResource(R.string.glossary_all)
            val all = allTerms?.let { go -> Action(label) { open = null; go() } }
            ExplanationBody(Explanation(stringResource(term.title), stringResource(term.meaning), action = all))
        }
    }
}

/** Where the characters of [match] stand, one box for every line they are on. */
private fun TextLayoutResult.lineBoxes(match: TermMatch): List<Rect> {
    if (match.end > layoutInput.text.length) return emptyList()
    return (getLineForOffset(match.start)..getLineForOffset(match.end - 1)).mapNotNull { line ->
        val start = maxOf(match.start, getLineStart(line))
        val end = minOf(match.end, getLineEnd(line, visibleEnd = true))
        if (start >= end) return@mapNotNull null
        Rect(getBoundingBox(start).left, getLineTop(line), getBoundingBox(end - 1).right, getLineBottom(line))
    }
}
