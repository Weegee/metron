// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.unit.toSize
import de.wg.metron.R
import de.wg.metron.core.analysis.Level
import de.wg.metron.store.TourMemory
import de.wg.metron.store.TourSeen
import kotlin.math.max

/**
 * One step of the introduction.
 *
 * @property id kept on the phone as seen: never give it to another meaning.
 * @property added counts up with every release that adds steps; of more than three new ones the youngest show.
 * @property pages the pages of the bar on which the element of the step stands.
 * @property leadsTo the route the element opens: getting there counts as "Next".
 * @property basicText stands in for [text] without any access, where the element is still locked.
 * @property newsOnly left out of the whole tour, which has at most five steps; shown to those who update.
 */
data class TourStep(
    val id: String,
    val added: Int,
    @param:StringRes val title: Int,
    @param:StringRes val text: Int,
    val pages: Set<Page>,
    val leadsTo: String,
    @param:StringRes val basicText: Int = text,
    val newsOnly: Boolean = false,
)

/**
 * All steps, in the order of the tour; the only place that lists them. A new visible control or view gets its step
 * here, with its texts in both languages and [tourTarget] at its element.
 */
object TourSteps {
    val APPS = TourStep("apps", 1, R.string.tour_apps_title, R.string.tour_apps_text, setOf(Page.OVERVIEW), Routes.APP,
        basicText = R.string.tour_apps_basic_text)
    val HARDWARE = TourStep("hardware", 2, R.string.group_hardware, R.string.tour_hardware_text, setOf(Page.OVERVIEW),
        Routes.SYSTEM)
    val HISTORY = TourStep("history", 1, R.string.page_history, R.string.tour_history_text, Page.entries.toSet(),
        Page.HISTORY.route)
    val FINDINGS = TourStep("findings", 1, R.string.page_findings, R.string.tour_findings_text, Page.entries.toSet(),
        Page.FINDINGS.route)
    val EXPLAIN = TourStep("explain", 4, R.string.tour_explain_title, R.string.tour_explain_text, setOf(Page.OVERVIEW),
        Routes.SYSTEM, newsOnly = true)
    val ACCESS = TourStep("access", 1, R.string.tour_access_title, R.string.tour_access_text,
        setOf(Page.OVERVIEW, Page.FINDINGS), Routes.SETUP)
    val DEBUG_LOG = TourStep("debug_log", 3, R.string.tour_debug_log_title, R.string.tour_debug_log_text,
        Page.entries.toSet(), Routes.SETTINGS, newsOnly = true)
    val HELP = TourStep("help", 4, R.string.tour_help_title, R.string.tour_help_text, Page.entries.toSet(),
        Routes.HELP, newsOnly = true)
    val SETTINGS = TourStep("settings", 1, R.string.settings_title, R.string.tour_settings_step_text, Page.entries.toSet(),
        Routes.SETTINGS)
    val all = listOf(APPS, HARDWARE, EXPLAIN, HISTORY, FINDINGS, ACCESS, DEBUG_LOG, HELP,
        SETTINGS)

    /**
     * The steps this phone has an element for: the row to the setup is gone once everything is set up, and where the
     * deep values are granted but cannot be read, the row reports that instead. The hardware is listed only with deep
     * values that name some.
     */
    fun shown(level: Level, dumpFailed: Boolean = false, hardware: Boolean = level == Level.DEEP) =
        all.filter { (it != ACCESS || level != Level.DEEP && !dumpFailed) && (it != HARDWARE && it != EXPLAIN || hardware) }

    fun shown(state: StartUiState) = shown(state.level, dumpFailed(state), state.level == Level.DEEP &&
        systemSections(state.apps, state.system).any { it.kind == RingKind.HARDWARE })
}

/** A running tour: its steps, the one it stands at, and whether it shows only what is new. */
data class TourRun(val steps: List<TourStep>, val current: TourStep, val news: Boolean)

/** How many new steps an update shows at most. */
private const val NEWS_AT_MOST = 3

/**
 * The tour that starts by itself: the whole one until one was finished or ended, going on where it was left, and
 * later only the steps not seen, the youngest three of them. Null for none.
 */
fun dueTour(seen: TourSeen, shown: List<TourStep>, all: List<TourStep> = TourSteps.all): TourRun? {
    val ids = seen.seen
    if (ids == null) {
        val whole = shown.filterNot { it.newsOnly }
        if (whole.isEmpty()) return null
        val left = all.indexOfFirst { it.id == seen.at }
        // The step left may be gone by now: then the one after it.
        val at = if (left < 0) whole.first() else whole.firstOrNull { all.indexOf(it) >= left } ?: whole.last()
        return TourRun(whole, at, news = false)
    }
    val youngest = shown.filter { it.id !in ids }.sortedByDescending { it.added }.take(NEWS_AT_MOST)
    val steps = shown.filter { it in youngest }
    return steps.firstOrNull()?.let { TourRun(steps, it, news = true) }
}

/** Where the element of a step stands: what of it can be seen, all of it, its name and what a tap does. */
class TourPlace(val owner: Any, val seen: Rect, val whole: Rect, val label: String, val use: (() -> Unit)?)

/** The tour of one activity: what runs, and where the elements of the steps stand. */
@Stable
class Tour(private val memory: TourMemory?, private val all: List<TourStep> = TourSteps.all) {
    var run by mutableStateOf<TourRun?>(null)
        private set
    /** Whether an element is left open right now: then no list may move it away. */
    var holds = false
    /** Whether it was already decided what starts by itself. */
    private var decided = false
    private var route: String? = null
    private val places = mutableStateMapOf<TourStep, TourPlace>()

    /** Starts what is due, once. Nothing without a memory that can be read and written. */
    fun offer(shown: List<TourStep>) {
        if (decided || memory == null) return
        decided = true
        val seen = memory.read() ?: return
        val due = dueTour(seen, shown, all) ?: return
        if (memory.keepAt(due.current.id)) run = due
    }

    /** The whole tour from the start, asked for in the settings. */
    fun again(shown: List<TourStep>) {
        decided = true
        val whole = shown.filterNot { it.newsOnly }
        run = whole.firstOrNull()?.let { TourRun(whole, it, news = false) }
    }

    /** The steps of the running tour that have an element now. */
    fun steps(shown: List<TourStep>) = run?.steps?.filter { it in shown }.orEmpty()

    /** To the next step, or with -1 to the one before; past either end the tour is over. */
    fun move(by: Int, shown: List<TourStep>) {
        val now = run ?: return
        val steps = steps(shown)
        val next = steps.getOrNull(steps.indexOf(now.current) + by) ?: return end()
        go(now, next)
    }

    /** Ended and skipped steps count as seen, also those without an element on this phone. */
    fun end() {
        memory?.finish(all.map { it.id })
        run = null
    }

    /** Moves on when the element of the current step is gone. */
    fun keepTo(shown: List<TourStep>) {
        val now = run ?: return
        if (now.current in shown) return
        val steps = steps(shown)
        val next = steps.firstOrNull { all.indexOf(it) > all.indexOf(now.current) } ?: steps.lastOrNull() ?: return end()
        go(now, next)
    }

    /** The app shows [route] now: coming to where the element of the step leads counts as next. */
    fun arrived(route: String, shown: List<TourStep>) {
        val before = this.route
        this.route = route
        if (before != null && before != route && run?.current?.leadsTo == route) move(1, shown)
    }

    fun placeOf(step: TourStep): TourPlace? = places[step]

    fun place(step: TourStep, place: TourPlace) {
        val old = places[step]
        if (old == null || old.owner !== place.owner || old.seen != place.seen || old.whole != place.whole ||
            old.label != place.label
        ) {
            places[step] = place
        }
    }

    fun forget(step: TourStep, owner: Any) {
        if (places[step]?.owner === owner) places.remove(step)
    }

    private fun go(now: TourRun, step: TourStep) {
        run = now.copy(current = step)
        memory?.keepAt(step.id)
    }

    companion object {
        /** Keeps the step across a rotation and a restart of the process. */
        fun saver(memory: TourMemory?): Saver<Tour, Any> = listSaver(
            save = { tour ->
                listOf(tour.decided, tour.route.orEmpty(), tour.run?.news == true, tour.run?.current?.id.orEmpty()) +
                    tour.run?.steps.orEmpty().map { it.id }
            },
            restore = { saved ->
                Tour(memory).also { tour ->
                    tour.decided = saved[0] as Boolean
                    tour.route = (saved[1] as String).ifEmpty { null }
                    val steps = saved.drop(4).mapNotNull { id -> tour.all.firstOrNull { it.id == id } }
                    val current = steps.firstOrNull { it.id == saved[3] }
                    if (current != null) tour.run = TourRun(steps, current, saved[2] as Boolean)
                }
            },
        )
    }
}

/** Null where no tour can run, as in a page rendered alone. */
val LocalTour = staticCompositionLocalOf<Tour?> { null }

/**
 * Marks the element of [step]. [label] names it to a screen reader and [use] is what a tap on it does; both stand in
 * for the element while the tour blocks everything else.
 */
fun Modifier.tourTarget(step: TourStep, label: String, use: (() -> Unit)? = null): Modifier = composed {
    val tour = LocalTour.current ?: return@composed Modifier
    val owner = remember { Any() }
    val latest by rememberUpdatedState(use)
    DisposableEffect(tour, step) { onDispose { tour.forget(step, owner) } }
    Modifier.onGloballyPositioned {
        val whole = Rect(it.positionInRoot(), it.size.toSize())
        tour.place(step, TourPlace(owner, it.boundsInRoot(), whole, label, use?.let { { latest?.invoke() } }))
    }
}

/** Space the card needs above or below the element at the standard font size. */
private val CARD_ROOM = 240.dp

/**
 * Scrolls [list] so that the element of the current step is seen with room for the card beside it. [items] names the
 * index of the item that holds the element of each step on this page.
 */
fun Modifier.tourScroll(list: LazyListState, items: Map<TourStep, Int>): Modifier = composed {
    val tour = LocalTour.current ?: return@composed Modifier
    val step = tour.run?.current
    val index = items[step]
    var view by remember { mutableStateOf<Rect?>(null) }
    val density = LocalDensity.current
    val laidOut = view != null
    val hold = remember(tour) { Hold(tour) }
    LaunchedEffect(step, index, laidOut) {
        val space = view
        if (step == null || index == null || space == null) return@LaunchedEffect
        val room = with(density) { CARD_ROOM.toPx() * fontScale }
        // Items that were not composed have no place yet: first to the item, then to the element in it.
        repeat(3) {
            withFrameNanos {}
            val whole = tour.placeOf(step)?.whole
            if (whole == null) {
                list.scrollToItem(index)
            } else {
                val inside = whole.top >= space.top && whole.bottom <= space.bottom
                if (inside && max(whole.top - space.top, space.bottom - whole.bottom) >= room) return@LaunchedEffect
                list.scrollBy(whole.top - space.top)
            }
        }
    }
    Modifier.nestedScroll(hold).onGloballyPositioned { view = it.boundsInRoot() }
}

/** A drag on the open element reaches the list below it. Takes the scroll away, so that the element stays. */
private class Hold(private val tour: Tour) : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource) =
        if (tour.holds && source == NestedScrollSource.UserInput) available else Offset.Zero

    override suspend fun onPreFling(available: Velocity) = if (tour.holds) available else Velocity.Zero
}

/**
 * The tour over the app: everything dimmed and blocked but the element of the step, which stays usable, and the card
 * beside it. Without the element nothing is drawn. Back goes one step back and at the first step ends the tour.
 * The access in [state] decides the steps and what the first one says.
 */
@Composable
fun TourOverlay(tour: Tour, state: StartUiState, onBack: () -> Unit, onNext: () -> Unit, onEnd: () -> Unit) {
    val shown = TourSteps.shown(state)
    val run = tour.run ?: return
    val steps = tour.steps(shown)
    val index = steps.indexOf(run.current)
    if (index < 0) return
    BackHandler { if (index > 0) onBack() else onEnd() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var width by remember { mutableIntStateOf(0) }
    var height by remember { mutableIntStateOf(0) }
    val insets = WindowInsets.safeDrawing
    val density = LocalDensity.current
    Box(
        Modifier.fillMaxSize().onGloballyPositioned {
            origin = it.positionInRoot()
            width = it.size.width
            height = it.size.height
        },
    ) {
        val place = tour.placeOf(run.current) ?: return@Box
        var hole = place.seen.translate(-origin.x, -origin.y).roundToIntRect()
        if (hole.width <= 0 || hole.height <= 0) return@Box
        // Where the card fits neither above nor below, only the upper part of the element stays open.
        with(density) {
            val gaps = 2 * GAP.roundToPx()
            val reserve = (CARD_AT_LEAST.toPx() * fontScale).toInt()
            val bottom = height - insets.getBottom(this) - gaps - reserve
            if (hole.top - insets.getTop(this) - gaps < reserve && hole.bottom > bottom) {
                hole = IntRect(hole.left, hole.top, hole.right, max(bottom, hole.top + 48.dp.roundToPx()))
            }
        }
        DisposableEffect(tour) {
            tour.holds = true
            onDispose { tour.holds = false }
        }
        Blocker(IntRect(0, 0, width, hole.top))
        Blocker(IntRect(0, hole.bottom, width, height))
        Blocker(IntRect(0, hole.top, hole.left, hole.bottom))
        Blocker(IntRect(hole.right, hole.top, width, hole.bottom))
        Dim(hole)
        // For a screen reader the element itself is blocked with the rest; this stands in for it. It takes no taps.
        Box(
            Modifier.at(hole).testTag(TOUR_TARGET).semantics {
                contentDescription = place.label
                place.use?.let { use ->
                    role = Role.Button
                    onClick { use(); true }
                }
            },
        )
        val position = stringResource(R.string.tour_position, index + 1, steps.size)
        val title = stringResource(run.current.title).let { if (run.news) stringResource(R.string.tour_new, it) else it }
        val name = stringResource(R.string.tour_name, index + 1, steps.size, title)
        val done = when {
            index + 1 < steps.size -> R.string.tour_next
            run.news -> R.string.tour_got_it
            else -> R.string.tour_done
        }
        val text = if (state.level == Level.BASIC) run.current.basicText else run.current.text
        Beside(hole) {
            TourCard(
                position, title, stringResource(text), name, stringResource(done),
                onBack = onBack.takeIf { index > 0 }, onNext = onNext, onEnd = onEnd,
            )
        }
    }
}

/** Between the element and the card, and between the card and the edge. */
private val GAP = 12.dp
/** The least height of the card at the standard font size: its buttons and a few lines, the rest scrolls. */
private val CARD_AT_LEAST = 200.dp
/** How far the frame stands off the element, so that it does not cut into an icon at its edge. */
private val AIR = 4.dp

const val TOUR_TARGET = "tour-target"
const val TOUR_CARD = "tour-card"

/** Exactly [rect], in pixels of the parent. */
private fun Modifier.at(rect: IntRect) = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints.fixed(rect.width.coerceAtLeast(0), rect.height.coerceAtLeast(0)))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(rect.left, rect.top) }
}

/** Takes every touch on [rect], so that nothing below gets it. */
@Composable
private fun Blocker(rect: IntRect) {
    Box(
        Modifier.at(rect).pointerInput(Unit) {
            awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
        },
    )
}

/** The dim around [hole] and the frame that makes it the one place that stands out. It neither slides nor blinks. */
@Composable
private fun Dim(hole: IntRect) {
    val scrim = MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f)
    val frame = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxSize()) {
        // Only what is drawn: touches get through exactly at the element.
        val air = AIR.toPx()
        val top = Offset(hole.left - air, hole.top - air)
        val size = Size(hole.width + 2 * air, hole.height + 2 * air)
        clipRect(top.x, top.y, top.x + size.width, top.y + size.height, ClipOp.Difference) { drawRect(scrim) }
        val line = 3.dp.toPx()
        drawRoundRect(
            frame, Offset(top.x - line / 2, top.y - line / 2), Size(size.width + line, size.height + line),
            CornerRadius(8.dp.toPx()), Stroke(line),
        )
    }
}

/**
 * Puts the card below [hole], or above it where it does not fit below. It is never taller than the larger of the two,
 * so that it covers no part of the element; its text scrolls then.
 */
@Composable
private fun Beside(hole: IntRect, card: @Composable () -> Unit) {
    val insets = WindowInsets.safeDrawing
    Layout(card, Modifier.fillMaxSize()) { measurables, constraints ->
        val gap = GAP.roundToPx()
        val margin = 16.dp.roundToPx()
        val left = insets.getLeft(this, layoutDirection) + margin
        val room = constraints.maxWidth - left - insets.getRight(this, layoutDirection) - margin
        val width = minOf(room, 400.dp.roundToPx())
        val above = hole.top - insets.getTop(this) - 2 * gap
        val below = constraints.maxHeight - insets.getBottom(this) - hole.bottom - 2 * gap
        val placed = measurables.single().measure(
            Constraints(minWidth = width, maxWidth = width, maxHeight = max(0, max(above, below))),
        )
        layout(constraints.maxWidth, constraints.maxHeight) {
            val y = if (placed.height <= below) hole.bottom + gap else hole.top - gap - placed.height
            placed.place(left + (room - width) / 2, y)
        }
    }
}

/** The card of a step. It takes the focus, and a screen reader reads [name] when it appears. */
@Composable
private fun TourCard(
    position: String, title: String, text: String, name: String, done: String,
    onBack: (() -> Unit)?, onNext: () -> Unit, onEnd: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(name) { focus.requestFocus() }
    Surface(
        Modifier.testTag(TOUR_CARD).semantics { paneTitle = name }.focusRequester(focus).focusable(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
    ) {
        Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp)) {
            // The next step starts at the top of its text, not where this one was scrolled to.
            Column(Modifier.weight(1f, fill = false).verticalScroll(key(name) { rememberScrollState() })) {
                Column(
                    Modifier.semantics(mergeDescendants = true) {
                        heading()
                        contentDescription = name
                    },
                ) {
                    Text(position, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(title, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleMedium)
                }
                Text(text, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
            }
            FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                TextButton(onEnd, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.tour_end)) }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    if (onBack != null) {
                        TextButton(onBack, Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.action_back)) }
                    }
                    Button(onNext, Modifier.heightIn(min = 48.dp)) { Text(done) }
                }
            }
        }
    }
}
