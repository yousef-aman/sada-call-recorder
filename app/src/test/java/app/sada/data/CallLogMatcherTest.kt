package app.sada.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class CallLogMatcherTest {
    private val startedAt = 1_795_963_025_000L

    private fun entryAt(dateMs: Long) = CallLogEntry("0551234567", null, 1, dateMs, 30)

    @Test
    fun entryThirtySecondsBeforeStartMatches() {
        val entry = entryAt(startedAt - 30_000)

        assertSame(entry, CallLogMatcher.match(startedAt, listOf(entry)))
    }

    @Test
    fun entryMoreThanTwoMinutesBeforeStartIsIgnored() {
        assertNull(CallLogMatcher.match(startedAt, listOf(entryAt(startedAt - 121_000))))
    }

    @Test
    fun entryMoreThanTenSecondsAfterStartIsIgnored() {
        assertNull(CallLogMatcher.match(startedAt, listOf(entryAt(startedAt + 11_000))))
    }

    @Test
    fun closestEntryToStartWins() {
        val far = entryAt(startedAt - 100_000)
        val near = entryAt(startedAt - 5_000)

        assertSame(near, CallLogMatcher.match(startedAt, listOf(far, near)))
    }

    @Test
    fun emptyListHasNoMatch() {
        assertNull(CallLogMatcher.match(startedAt, emptyList()))
    }

    @Test
    fun callTypeMapsToDirection() {
        assertEquals(Direction.INCOMING, CallLogMatcher.direction(1))
        assertEquals(Direction.OUTGOING, CallLogMatcher.direction(2))
        assertEquals(Direction.UNKNOWN, CallLogMatcher.direction(3))
        assertEquals(Direction.UNKNOWN, CallLogMatcher.direction(5))
    }
}
