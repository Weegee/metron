// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import de.wg.metron.core.analysis.Level
import de.wg.metron.store.TourMemory
import de.wg.metron.store.TourSeen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What starts by itself, what counts as seen and what the phone keeps of it. */
@RunWith(RobolectricTestRunner::class)
class TourTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val preferences = context.getSharedPreferences("tour", Context.MODE_PRIVATE)
    private val memory = TourMemory(preferences)

    private val all = TourSteps.all
    private val usage = TourSteps.shown(Level.USAGE)
    private val deep = TourSteps.shown(Level.DEEP)

    private fun ids(steps: List<TourStep>) = steps.map { it.id }

    /** A step as a later release might add it. */
    private fun added(id: String, release: Int) = TourSteps.APPS.copy(id = id, added = release)

    @Test
    fun theIdsNeverChange() {
        // Kept on phones: a new step gets a new line here, an old one stays as it is.
        assertEquals(listOf("apps", "hardware", "explain", "history", "findings", "access", "debug_log", "help", "settings"), ids(all))
    }

    @Test
    fun theRowToTheSetupIsAStepOnlyWhileSomethingIsMissing() {
        assertEquals(all - TourSteps.HARDWARE - TourSteps.EXPLAIN, TourSteps.shown(Level.BASIC))
        assertEquals(all - TourSteps.HARDWARE - TourSteps.EXPLAIN, usage)
        assertEquals(all - TourSteps.ACCESS, deep)
        // Nothing to point at when Android names no hardware.
        assertEquals(deep - TourSteps.HARDWARE - TourSteps.EXPLAIN, TourSteps.shown(UiFixtures.deep.copy(system = emptyList())))
    }

    @Test
    fun atFirstTheWholeTourFromTheStart() {
        val run = dueTour(TourSeen(null, null), usage)!!
        // Without the steps that only an update brings.
        assertEquals(usage - TourSteps.DEBUG_LOG - TourSteps.EXPLAIN - TourSteps.HELP, run.steps)
        assertEquals(TourSteps.APPS, run.current)
        assertEquals(false, run.news)
    }

    @Test
    fun interruptedItGoesOnAtTheSameStep() {
        assertEquals(TourSteps.FINDINGS, dueTour(TourSeen(null, "findings"), usage)!!.current)
        // The step it stood at has no element any more: the one after it.
        assertEquals(TourSteps.SETTINGS, dueTour(TourSeen(null, "access"), deep)!!.current)
        assertEquals(TourSteps.APPS, dueTour(TourSeen(null, "gone"), usage)!!.current)
    }

    @Test
    fun endedCountsAsSeen() {
        val tour = Tour(memory)
        tour.offer(deep)
        tour.end()
        assertNull(tour.run)
        // Also the step without an element here.
        assertEquals(TourSeen(ids(all).toSet(), null), memory.read())
        assertNull(dueTour(memory.read()!!, usage))
    }

    @Test
    fun finishedAtTheLastStepCountsAsSeen() {
        val tour = Tour(memory)
        tour.offer(usage)
        repeat(usage.size) { tour.move(1, usage) }
        assertNull(tour.run)
        assertEquals(ids(all).toSet(), memory.read()!!.seen)
    }

    @Test
    fun afterAnUpdateOnlyTheNewSteps() {
        val new = added("new", 2)
        val run = dueTour(TourSeen(ids(all).toSet(), null), usage + new, all + new)!!
        assertEquals(listOf(new), run.steps)
        assertEquals(true, run.news)
    }

    @Test
    fun ofMoreThanThreeNewOnesTheYoungestAndTheRestCountsAsSeen() {
        val new = listOf(added("a", 2), added("b", 4), added("c", 3), added("d", 4), added("e", 2))
        val run = dueTour(TourSeen(ids(all).toSet(), null), usage + new, all + new)!!
        // In the order of the tour.
        assertEquals(listOf("b", "c", "d"), ids(run.steps))
        memory.finish(ids(all))
        val tour = Tour(memory, all + new)
        tour.offer(usage + new)
        tour.end()
        assertEquals(ids(all + new).toSet(), memory.read()!!.seen)
    }

    @Test
    fun itStartsOnlyOnce() {
        val tour = Tour(memory)
        tour.offer(usage)
        tour.move(1, usage)
        tour.offer(usage)
        assertEquals(TourSteps.HISTORY, tour.run!!.current)
    }

    @Test
    fun theStepLeftIsKept() {
        val tour = Tour(memory)
        tour.offer(usage)
        tour.move(1, usage)
        tour.move(1, usage)
        assertEquals("findings", memory.read()!!.at)
        val next = Tour(memory)
        next.offer(usage)
        assertEquals(TourSteps.FINDINGS, next.run!!.current)
    }

    @Test
    fun anElementThatGoesAwayIsPassedOver() {
        val tour = Tour(memory)
        tour.again(usage)
        repeat(3) { tour.move(1, usage) }
        assertEquals(TourSteps.ACCESS, tour.run!!.current)
        tour.keepTo(deep)
        assertEquals(TourSteps.SETTINGS, tour.run!!.current)
        assertEquals(4, tour.steps(deep).size)
    }

    @Test
    fun unreadableStateMeansNoTourByItself() {
        preferences.edit().putInt("seen", 1).commit()
        assertNull(memory.read())
        val tour = Tour(memory)
        tour.offer(usage)
        assertNull(tour.run)
    }

    @Test
    fun stateThatCannotBeWrittenMeansNoTourByItself() {
        val full = object : SharedPreferences by preferences {
            override fun edit(): SharedPreferences.Editor {
                val editor = preferences.edit()
                return object : SharedPreferences.Editor by editor {
                    override fun commit() = false
                }
            }
        }
        val tour = Tour(TourMemory(full))
        tour.offer(usage)
        assertNull(tour.run)
    }

    @Test
    fun withoutAMemoryOnlyOnRequest() {
        val tour = Tour(null)
        tour.offer(usage)
        assertNull(tour.run)
        tour.again(usage)
        assertEquals(TourSteps.APPS, tour.run!!.current)
    }
}
