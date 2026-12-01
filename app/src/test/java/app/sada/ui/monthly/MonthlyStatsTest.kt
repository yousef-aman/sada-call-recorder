package app.sada.ui.monthly

import app.sada.data.Direction
import app.sada.data.Recording
import java.lang.reflect.Modifier
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthlyStatsTest {
    private val zone = ZoneId.of("UTC")
    private val november = YearMonth.of(2026, 11)

    private fun call(
        date: String,
        durationMs: Long,
        direction: Direction = Direction.INCOMING,
        you: Long? = null,
        them: Long? = null,
        time: LocalTime = LocalTime.NOON,
    ) = Recording(
        mediaUri = "content://x",
        fileName = "secret-name.m4a",
        startedAt = LocalDate.parse(date).atTime(time).atZone(zone).toInstant().toEpochMilli(),
        durationMs = durationMs,
        number = "+966500000000",
        contactName = "Someone",
        direction = direction,
        youSpeechMs = you,
        themSpeechMs = them,
    )

    private fun stats(vararg calls: Recording) = MonthlyStats.of(calls.toList(), november, zone)

    @Test
    fun totalsCountsAndDirections() {
        val s = stats(
            call("2026-11-02", 60_000, Direction.INCOMING),
            call("2026-11-03", 120_000, Direction.OUTGOING),
            call("2026-11-04", 30_000, Direction.UNKNOWN),
        )
        assertEquals(210_000L, s.totalMs)
        assertEquals(3, s.calls)
        assertEquals(1, s.incoming)
        assertEquals(1, s.outgoing)
    }

    @Test
    fun longestAndAverage() {
        val s = stats(call("2026-11-02", 60_000), call("2026-11-03", 180_000), call("2026-11-04", 30_000))
        assertEquals(180_000L, s.longestMs)
        assertEquals(90_000L, s.averageMs)
    }

    @Test
    fun otherMonthsAreIgnoredUsingTheZone() {
        val s = stats(call("2026-10-31", 60_000, time = LocalTime.of(23, 59)), call("2026-12-01", 60_000), call("2026-11-30", 5_000))
        assertEquals(1, s.calls)
        assertEquals(5_000L, s.totalMs)
    }

    @Test
    fun emptyMonth() {
        val s = stats()
        assertEquals(0, s.calls)
        assertTrue(s.isEmpty)
        assertNull(s.busiestDay)
        assertEquals(0L, s.averageMs)
        assertNull(s.averageSharePercent)
    }

    @Test
    fun busiestWeekdayByCallCount() {
        // 2026-11-02 and 2026-11-09 are Mondays, 2026-11-03 is a Tuesday
        val s = stats(call("2026-11-02", 1_000), call("2026-11-09", 1_000), call("2026-11-03", 900_000))
        assertEquals(DayOfWeek.MONDAY, s.busiestDay)
    }

    @Test
    fun busiestWeekdayTieBreaksOnDuration() {
        val s = stats(call("2026-11-02", 1_000), call("2026-11-03", 900_000))
        assertEquals(DayOfWeek.TUESDAY, s.busiestDay)
    }

    @Test
    fun listenerCallsUseSharesUnderThirtyFivePercent() {
        val s = stats(
            call("2026-11-02", 60_000, you = 10_000, them = 50_000),
            call("2026-11-03", 60_000, you = 21_000, them = 39_000),
            call("2026-11-04", 60_000, you = 30_000, them = 30_000),
            call("2026-11-05", 60_000),
        )
        assertEquals(1, s.listenerCalls)
        assertEquals(3, s.callsWithShare)
    }

    @Test
    fun averageShareNeedsThreeCallsWithStats() {
        val two = stats(call("2026-11-02", 60_000, you = 30_000, them = 30_000), call("2026-11-03", 60_000, you = 30_000, them = 30_000))
        assertNull(two.averageSharePercent)
        val three = stats(
            call("2026-11-02", 60_000, you = 10_000, them = 50_000),
            call("2026-11-03", 60_000, you = 30_000, them = 30_000),
            call("2026-11-04", 60_000, you = 50_000, them = 10_000),
        )
        assertEquals(50, three.averageSharePercent)
    }

    @Test
    fun tooShortSpeechIsNotCounted() {
        val s = stats(call("2026-11-02", 3_000, you = 1_000, them = 2_000))
        assertEquals(0, s.callsWithShare)
    }

    @Test
    fun tilesFitFourToSix() {
        assertEquals(
            listOf(Tile.HOURS, Tile.CALLS, Tile.LONGEST, Tile.AVERAGE, Tile.BUSIEST),
            stats(call("2026-11-02", 60_000)).tiles(),
        )
        val withShare = stats(call("2026-11-02", 60_000, you = 10_000, them = 50_000))
        assertEquals(6, withShare.tiles().size)
        assertEquals(Tile.LISTENER, withShare.tiles().last())
    }

    @Test
    fun cardDataHoldsNoTextOnlyNumbers() {
        val allowed = setOf(Long::class.javaPrimitiveType, Int::class.javaPrimitiveType, Int::class.javaObjectType, DayOfWeek::class.java, YearMonth::class.java)
        val fields = MonthlyStats::class.java.declaredFields.filter { !Modifier.isStatic(it.modifiers) }
        assertTrue(fields.isNotEmpty())
        fields.forEach { assertTrue("${it.name}: ${it.type}", it.type in allowed) }
        assertFalse(fields.any { it.name.contains("name", true) || it.name.contains("number", true) || it.name.contains("uri", true) })
    }

    @Test
    fun monthsListIsSortedAndDistinct() {
        val months = MonthPicker.months(
            listOf(call("2026-11-02", 1), call("2026-09-02", 1), call("2026-11-20", 1), call("2025-12-31", 1)),
            zone,
        )
        assertEquals(listOf(YearMonth.of(2025, 12), YearMonth.of(2026, 9), YearMonth.of(2026, 11)), months)
    }

    @Test
    fun defaultsToPreviousMonthInFirstSevenDays() {
        val months = listOf(YearMonth.of(2026, 10), YearMonth.of(2026, 11))
        assertEquals(YearMonth.of(2026, 10), MonthPicker.default(LocalDate.of(2026, 11, 7), months))
        assertEquals(YearMonth.of(2026, 11), MonthPicker.default(LocalDate.of(2026, 11, 8), months))
    }

    @Test
    fun defaultFallsBackToLatestEarlierMonthThenEarliest() {
        val months = listOf(YearMonth.of(2026, 8), YearMonth.of(2026, 9))
        assertEquals(YearMonth.of(2026, 9), MonthPicker.default(LocalDate.of(2026, 11, 20), months))
        assertEquals(YearMonth.of(2026, 8), MonthPicker.default(LocalDate.of(2026, 5, 20), months))
        assertNull(MonthPicker.default(LocalDate.of(2026, 5, 20), emptyList()))
    }

    @Test
    fun neighboursStayInsideAvailableMonths() {
        val months = listOf(YearMonth.of(2026, 8), YearMonth.of(2026, 10), YearMonth.of(2026, 11))
        assertEquals(YearMonth.of(2026, 8), MonthPicker.previous(YearMonth.of(2026, 10), months))
        assertNull(MonthPicker.previous(YearMonth.of(2026, 8), months))
        assertEquals(YearMonth.of(2026, 11), MonthPicker.next(YearMonth.of(2026, 10), months))
        assertNull(MonthPicker.next(YearMonth.of(2026, 11), months))
    }

    @Test
    fun dotShowsOnlyInFirstSevenDaysWhenPreviousMonthIsUnopened() {
        val months = listOf(YearMonth.of(2026, 10), YearMonth.of(2026, 11))
        assertTrue(MonthPicker.showDot(LocalDate.of(2026, 11, 1), months, openedMonth = null))
        assertTrue(MonthPicker.showDot(LocalDate.of(2026, 11, 7), months, openedMonth = "2026-09"))
        assertFalse(MonthPicker.showDot(LocalDate.of(2026, 11, 8), months, openedMonth = null))
        assertFalse(MonthPicker.showDot(LocalDate.of(2026, 11, 3), months, openedMonth = "2026-10"))
        assertFalse(MonthPicker.showDot(LocalDate.of(2026, 11, 3), listOf(YearMonth.of(2026, 11)), openedMonth = null))
    }

    @Test
    fun opensCountAsReadingOnlyForThePreviousMonth() {
        assertEquals("2026-10", MonthPicker.openedKey(LocalDate.of(2026, 11, 3), YearMonth.of(2026, 10)))
        assertNull(MonthPicker.openedKey(LocalDate.of(2026, 11, 3), YearMonth.of(2026, 11)))
        assertEquals("2025-12", MonthPicker.openedKey(LocalDate.of(2026, 1, 2), YearMonth.of(2025, 12)))
    }
}
