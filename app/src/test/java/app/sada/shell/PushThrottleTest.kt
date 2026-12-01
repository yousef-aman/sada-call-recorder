package app.sada.shell

import org.junit.Assert.assertEquals
import org.junit.Test

class PushThrottleTest {
    @Test
    fun firstPushGoesAtOnce() {
        assertEquals(0L, PushThrottle(1000).delayBefore(now = 5000))
    }

    @Test
    fun pushSoonAfterAnotherWaitsTheRest() {
        val throttle = PushThrottle(1000)
        throttle.pushed(at = 5000)
        assertEquals(1000L, throttle.delayBefore(now = 5000))
        assertEquals(700L, throttle.delayBefore(now = 5300))
    }

    @Test
    fun pushAfterTheIntervalGoesAtOnce() {
        val throttle = PushThrottle(1000)
        throttle.pushed(at = 5000)
        assertEquals(0L, throttle.delayBefore(now = 6000))
        assertEquals(0L, throttle.delayBefore(now = 60_000))
    }
}
