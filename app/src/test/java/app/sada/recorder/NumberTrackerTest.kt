package app.sada.recorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NumberTrackerTest {
    @Test
    fun keepsLastNonEmptyNumber() {
        val tracker = NumberTracker()
        tracker.offer(null)
        tracker.offer("0551234567")
        tracker.offer(null)
        tracker.offer("")
        assertEquals("0551234567", tracker.current)
    }

    @Test
    fun newerNumberReplacesOlder() {
        val tracker = NumberTracker()
        tracker.offer("0551234567")
        tracker.offer("0509876543")
        assertEquals("0509876543", tracker.current)
    }

    @Test
    fun resetForgetsTheNumber() {
        val tracker = NumberTracker()
        tracker.offer("0551234567")
        tracker.reset()
        assertNull(tracker.current)
    }
}
