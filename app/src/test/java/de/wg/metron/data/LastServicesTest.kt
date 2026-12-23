// SPDX-License-Identifier: GPL-3.0-or-later
package de.wg.metron.data

import android.app.usage.UsageEvents.Event
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LastServicesTest {
    private val types = listOf(
        Event.FOREGROUND_SERVICE_START, Event.FOREGROUND_SERVICE_START, Event.FOREGROUND_SERVICE_START,
        Event.FOREGROUND_SERVICE_STOP, Event.FOREGROUND_SERVICE_STOP, Event.DEVICE_SHUTDOWN, Event.DEVICE_STARTUP,
    )

    private fun stream(random: Random, count: Int): List<UseEvent> {
        var time = 0L
        return List(count) {
            time += random.nextLong(1, 1_000)
            val type = types[random.nextInt(if (random.nextInt(10) == 0) types.size else 5)]
            UseEvent(type, "org.example.app${random.nextInt(4)}", "Svc${random.nextInt(3)}", time)
        }
    }

    /** Any stream cut anywhere: the shortened first part and the rest say the same as all of it. */
    @Test
    fun theRestSaysTheSameAfterTheShortenedPart() {
        repeat(3_000) { seed ->
            val random = Random(seed)
            val all = stream(random, random.nextInt(2, 60))
            val cut = random.nextInt(1, all.size)
            val from = all[cut - 1].timeMs + 1
            val to = all.last().timeMs + random.nextLong(1, 5_000)
            val short = lastServices(all.take(cut))
            val expected = UsageWalk.of(all.asSequence(), from, to).services
            assertEquals("seed $seed", expected, UsageWalk.of(short.asSequence() + all.drop(cut), from, to).services)
            // Shortened again, as when the file is brought up to date.
            val twice = lastServices(short + all.subList(cut, (cut + all.size) / 2))
            assertEquals("seed $seed twice", UsageWalk.of(all.asSequence(), to - 1, to).services,
                UsageWalk.of(twice.asSequence() + all.drop((cut + all.size) / 2), to - 1, to).services)
        }
    }

    @Test
    fun aThousandRestartsOfAServiceLeaveOnePair() {
        val events = (1L..1_000).flatMap {
            listOf(UseEvent(Event.FOREGROUND_SERVICE_START, "org.example.sync", "Svc", it * 10),
                UseEvent(Event.FOREGROUND_SERVICE_STOP, "org.example.sync", "Svc", it * 10 + 5))
        }
        assertTrue(lastServices(events).size <= 2)
    }
}
