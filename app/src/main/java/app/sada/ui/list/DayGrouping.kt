package app.sada.ui.list

import app.sada.data.Recording
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class DayBucket { TODAY, YESTERDAY, OLDER }

data class DayGroup(val date: LocalDate, val bucket: DayBucket, val items: List<Recording>)

object DayGrouping {
    fun group(items: List<Recording>, today: LocalDate, zone: ZoneId): List<DayGroup> =
        items.sortedByDescending { it.startedAt }
            .groupBy { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() }
            .map { (date, dayItems) -> DayGroup(date, bucketOf(date, today), dayItems) }

    private fun bucketOf(date: LocalDate, today: LocalDate): DayBucket = when (date) {
        today -> DayBucket.TODAY
        today.minusDays(1) -> DayBucket.YESTERDAY
        else -> DayBucket.OLDER
    }
}
