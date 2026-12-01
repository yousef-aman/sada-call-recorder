package app.sada.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class DeveloperTapsTest {
    private fun run(vararg times: Long): List<TapEvent> {
        var state = TapState()
        return times.map { at ->
            val result = DeveloperTaps.tap(state, at)
            state = result.state
            result.event
        }
    }

    @Test
    fun firstThreeTapsAreSilent() {
        assertEquals(List(3) { TapEvent.None }, run(0, 100, 200))
    }

    @Test
    fun tapsFourToSixCountDown() {
        val events = run(0, 100, 200, 300, 400, 500)
        assertEquals(listOf(TapEvent.StepsAway(3), TapEvent.StepsAway(2), TapEvent.StepsAway(1)), events.drop(3))
    }

    @Test
    fun seventhTapSaysAlreadyDeveloper() {
        assertEquals(TapEvent.AlreadyDeveloper, run(0, 100, 200, 300, 400, 500, 600).last())
    }

    @Test
    fun counterRestartsAfterTheSeventhTap() {
        val events = run(0, 100, 200, 300, 400, 500, 600, 700)
        assertEquals(TapEvent.None, events.last())
    }

    @Test
    fun pauseOfThreeSecondsResetsTheCount() {
        val events = run(0, 100, 200, 300, 3_300, 3_400, 3_500, 3_600)
        assertEquals(TapEvent.StepsAway(3), events.last())
    }

    @Test
    fun gapJustUnderThreeSecondsKeepsTheCount() {
        val events = run(0, 100, 200, 300, 3_299)
        assertEquals(TapEvent.StepsAway(2), events.last())
    }

    @Test
    fun gapIsMeasuredFromTheLastTapNotTheFirst() {
        val events = run(0, 2_000, 4_000, 6_000, 8_000)
        assertEquals(TapEvent.StepsAway(2), events.last())
    }
}
