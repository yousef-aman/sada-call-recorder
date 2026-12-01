package app.sada.shell

import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TeardownTest {
    @Test
    fun cleanupStillRunsWhenTheJoinIsInterrupted() {
        val steps = mutableListOf<String>()
        val pump = Thread { runCatching { Thread.sleep(60_000) } }.apply { isDaemon = true; start() }
        Thread.currentThread().interrupt()

        val written = try {
            Teardown.run(
                pump = pump,
                joinMs = 60_000,
                closeInput = { steps += "closeInput" },
                finish = { steps += "finish"; true },
                release = { steps += "release" },
            )
        } finally {
            assertTrue("interrupt status must be kept", Thread.interrupted())
            pump.interrupt()
        }

        assertTrue(written)
        assertEquals(listOf("closeInput", "finish", "release"), steps)
    }

    @Test
    fun finishWaitsForThePumpToEnd() {
        val pumpDone = AtomicBoolean(false)
        val pump = Thread { Thread.sleep(100); pumpDone.set(true) }.apply { start() }
        var doneAtFinish = false

        Teardown.run(
            pump = pump,
            joinMs = 5_000,
            closeInput = {},
            finish = { doneAtFinish = pumpDone.get(); false },
            release = {},
        )

        assertTrue(doneAtFinish)
    }

    @Test
    fun releaseStillRunsWhenFinishFails() {
        val steps = mutableListOf<String>()

        val written = Teardown.run(
            pump = null,
            joinMs = 5_000,
            closeInput = {},
            finish = { throw IllegalStateException("muxer error") },
            release = { steps += "release" },
        )

        assertEquals(false, written)
        assertEquals(listOf("release"), steps)
    }

    @Test
    fun runsWithoutAPumpThread() {
        val steps = mutableListOf<String>()

        val written = Teardown.run(
            pump = null,
            joinMs = 5_000,
            closeInput = { steps += "closeInput" },
            finish = { steps += "finish"; false },
            release = { steps += "release" },
        )

        assertEquals(false, written)
        assertEquals(listOf("closeInput", "finish", "release"), steps)
    }
}
