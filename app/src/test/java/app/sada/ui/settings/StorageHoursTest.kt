package app.sada.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class StorageHoursTest {
    private fun bytesFor(hours: Double) = (hours * 3600 * StorageHours.BYTES_PER_SECOND).toLong()

    @Test
    fun oneHourIsTwentyEightPointEightMegabytes() {
        assertEquals(28_800_000L, StorageHours.BYTES_PER_SECOND * 3600)
    }

    @Test
    fun belowTenHoursShowsOneDecimal() {
        assertEquals("0.5", StorageHours.format(bytesFor(0.5)))
        assertEquals("3.2", StorageHours.format(bytesFor(3.2)))
        assertEquals("9.9", StorageHours.format(bytesFor(9.9)))
    }

    @Test
    fun justBelowTenDoesNotRoundToTenPointZero() {
        assertEquals("10", StorageHours.format(bytesFor(9.97)))
    }

    @Test
    fun tenToAThousandRoundsToTheNearestTen() {
        assertEquals("10", StorageHours.format(bytesFor(10.0)))
        assertEquals("120", StorageHours.format(bytesFor(124.0)))
        assertEquals("130", StorageHours.format(bytesFor(125.0)))
        assertEquals("990", StorageHours.format(bytesFor(990.0)))
    }

    @Test
    fun aThousandAndAboveRoundsToTheNearestHundredWithGrouping() {
        assertEquals("1,000", StorageHours.format(bytesFor(1_040.0)))
        assertEquals("6,900", StorageHours.format(bytesFor(6_912.0)))
        assertEquals("12,300", StorageHours.format(bytesFor(12_340.0)))
    }

    @Test
    fun justBelowAThousandRoundsUpIntoGrouping() {
        assertEquals("1,000", StorageHours.format(bytesFor(998.0)))
    }

    @Test
    fun zeroAndNegativeShowZero() {
        assertEquals("0.0", StorageHours.format(0))
        assertEquals("0.0", StorageHours.format(-5))
    }
}
