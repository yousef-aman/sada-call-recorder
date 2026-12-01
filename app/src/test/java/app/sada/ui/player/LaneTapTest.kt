package app.sada.ui.player

import app.sada.speech.Segment
import org.junit.Assert.assertEquals
import org.junit.Test

class LaneTapTest {
    private val segments = listOf(Segment(1_000, 3_000), Segment(5_000, 6_000), Segment(6_400, 9_000))

    @Test
    fun tapInsideASegmentSeeksToItsStart() {
        assertEquals(5_000L, LaneTap.seekTarget(segments, tapMs = 5_500, toleranceMs = 100))
    }

    @Test
    fun tapJustBesideASegmentStillHitsIt() {
        assertEquals(1_000L, LaneTap.seekTarget(segments, tapMs = 920, toleranceMs = 100))
        assertEquals(1_000L, LaneTap.seekTarget(segments, tapMs = 3_080, toleranceMs = 100))
    }

    @Test
    fun tapBetweenCloseSegmentsPicksTheNearerOne() {
        assertEquals(5_000L, LaneTap.seekTarget(segments, tapMs = 6_150, toleranceMs = 300))
        assertEquals(6_400L, LaneTap.seekTarget(segments, tapMs = 6_300, toleranceMs = 300))
    }

    @Test
    fun tapOnEmptyLaneSeeksToThatPoint() {
        assertEquals(4_000L, LaneTap.seekTarget(segments, tapMs = 4_000, toleranceMs = 100))
        assertEquals(4_000L, LaneTap.seekTarget(emptyList(), tapMs = 4_000, toleranceMs = 100))
    }

    @Test
    fun positionMapsAcrossTheLaneWidth() {
        assertEquals(0L, LaneTap.msAt(x = -5f, width = 200f, durationMs = 10_000))
        assertEquals(5_000L, LaneTap.msAt(x = 100f, width = 200f, durationMs = 10_000))
        assertEquals(10_000L, LaneTap.msAt(x = 250f, width = 200f, durationMs = 10_000))
        assertEquals(0L, LaneTap.msAt(x = 100f, width = 0f, durationMs = 10_000))
    }
}
