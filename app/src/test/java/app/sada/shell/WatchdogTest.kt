package app.sada.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class WatchdogTest {
    private fun feed(vararg reads: Boolean?): List<Boolean> {
        val watchdog = Watchdog()
        return reads.map { watchdog.onRead(it) }
    }

    @Test
    fun twoIdleReadsInARowStop() {
        assertEquals(listOf(false, true), feed(false, false))
    }

    @Test
    fun activeReadResetsTheCount() {
        assertEquals(listOf(false, false, false), feed(false, true, false))
    }

    @Test
    fun unknownReadResetsTheCount() {
        assertEquals(listOf(false, false, false), feed(false, null, false))
    }

    @Test
    fun unknownReadsNeverStop() {
        assertEquals(listOf(false, false, false, false), feed(null, null, null, null))
    }

    @Test
    fun zeroIdleReadsIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            Watchdog(idleReadsToStop = 0)
        }
    }
}
