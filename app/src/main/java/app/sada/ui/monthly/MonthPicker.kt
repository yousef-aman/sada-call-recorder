package app.sada.ui.monthly

import app.sada.data.Recording
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

object MonthPicker {
    const val RECAP_DAYS = 7

    fun months(recordings: List<Recording>, zone: ZoneId): List<YearMonth> =
        recordings.map { YearMonth.from(Instant.ofEpochMilli(it.startedAt).atZone(zone)) }.distinct().sorted()

    fun default(today: LocalDate, months: List<YearMonth>): YearMonth? {
        val current = YearMonth.from(today)
        val wanted = if (today.dayOfMonth <= RECAP_DAYS) current.minusMonths(1) else current
        return months.lastOrNull { it <= wanted } ?: months.firstOrNull()
    }

    fun previous(month: YearMonth, months: List<YearMonth>): YearMonth? = months.lastOrNull { it < month }

    fun next(month: YearMonth, months: List<YearMonth>): YearMonth? = months.firstOrNull { it > month }

    fun showDot(today: LocalDate, months: List<YearMonth>, openedMonth: String?): Boolean {
        if (today.dayOfMonth > RECAP_DAYS) return false
        val previous = YearMonth.from(today).minusMonths(1)
        return previous in months && openedMonth != previous.toString()
    }

    // Opening the previous month's card inside the recap window is what clears the dot
    fun openedKey(today: LocalDate, shown: YearMonth): String? =
        shown.takeIf { it == YearMonth.from(today).minusMonths(1) }?.toString()
}
