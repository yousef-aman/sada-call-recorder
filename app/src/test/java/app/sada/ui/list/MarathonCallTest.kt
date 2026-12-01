package app.sada.ui.list

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarathonCallTest {
    private val hour = 60 * 60 * 1000L

    @Test
    fun exactlyAnHourIsAMarathon() = assertTrue(MarathonCall.isMarathon(hour))

    @Test
    fun aMillisecondShortIsNot() = assertFalse(MarathonCall.isMarathon(hour - 1))

    @Test
    fun longerCallsAre() = assertTrue(MarathonCall.isMarathon(3 * hour))

    @Test
    fun zeroAndNegativeAreNot() {
        assertFalse(MarathonCall.isMarathon(0))
        assertFalse(MarathonCall.isMarathon(-hour))
    }
}
