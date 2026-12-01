package app.sada.ui.list

import app.sada.data.Recording
import app.sada.data.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class DayGroupingTest {
    private val zone = ZoneId.of("Asia/Riyadh")
    private val today = LocalDate.of(2026, 11, 29)

    @Test
    fun groupsTodayYesterdayAndOlderNewestFirst() {
        val items = listOf(
            recording(id = 1, date = today.minusDays(5), hour = 10, minute = 0),
            recording(id = 2, date = today, hour = 0, minute = 30),
            recording(id = 3, date = today.minusDays(1), hour = 23, minute = 59),
            recording(id = 4, date = today, hour = 14, minute = 0),
        )

        val groups = DayGrouping.group(items, today, zone)

        assertEquals(listOf(DayBucket.TODAY, DayBucket.YESTERDAY, DayBucket.OLDER), groups.map { it.bucket })
        assertEquals(listOf(today, today.minusDays(1), today.minusDays(5)), groups.map { it.date })
        assertEquals(listOf(4L, 2L), groups[0].items.map { it.id })
        assertEquals(listOf(3L), groups[1].items.map { it.id })
        assertEquals(listOf(1L), groups[2].items.map { it.id })
    }

    @Test
    fun justAfterMidnightIsToday() {
        val groups = DayGrouping.group(listOf(recording(id = 1, date = today, hour = 0, minute = 30)), today, zone)

        assertEquals(DayBucket.TODAY, groups.single().bucket)
    }

    @Test
    fun justBeforeMidnightYesterdayIsYesterday() {
        val groups = DayGrouping.group(
            listOf(recording(id = 1, date = today.minusDays(1), hour = 23, minute = 59)),
            today,
            zone,
        )

        assertEquals(DayBucket.YESTERDAY, groups.single().bucket)
    }

    @Test
    fun olderDaysKeepSeparateGroups() {
        val items = listOf(
            recording(id = 1, date = today.minusDays(3), hour = 9, minute = 0),
            recording(id = 2, date = today.minusDays(7), hour = 9, minute = 0),
        )

        val groups = DayGrouping.group(items, today, zone)

        assertEquals(listOf(today.minusDays(3), today.minusDays(7)), groups.map { it.date })
        assertTrue(groups.all { it.bucket == DayBucket.OLDER })
    }

    @Test
    fun emptyListHasNoGroups() {
        assertEquals(emptyList<DayGroup>(), DayGrouping.group(emptyList(), today, zone))
    }

    private fun recording(id: Long, date: LocalDate, hour: Int, minute: Int) = Recording(
        id = id,
        mediaUri = "content://media/external/audio/media/$id",
        fileName = "Sada_$id.m4a",
        startedAt = date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli(),
        status = Status.DONE,
    )
}
