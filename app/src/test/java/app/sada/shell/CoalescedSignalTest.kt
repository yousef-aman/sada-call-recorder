package app.sada.shell

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoalescedSignalTest {
    @Test
    fun manyRaisesWakeOneWait() {
        val signal = CoalescedSignal()
        repeat(3) { signal.raise() }
        signal.await()
        assertTrue("a second wait should block", blocks(signal))
    }

    @Test
    fun aRaiseAfterTheWaitWakesTheNextOne() {
        val signal = CoalescedSignal()
        signal.raise()
        signal.await()
        signal.raise()
        assertFalse("the wait should return at once", blocks(signal))
    }

    private fun blocks(signal: CoalescedSignal): Boolean {
        val waiter = Thread { signal.await() }
        waiter.start()
        waiter.join(WAIT_MS)
        val blocked = waiter.isAlive
        if (blocked) {
            signal.raise()
            waiter.join()
        }
        return blocked
    }

    private companion object {
        const val WAIT_MS = 200L
    }
}
