package app.sada.ui.monthly

import app.sada.data.Direction
import app.sada.data.Recording
import app.sada.speech.TalkMood
import app.sada.speech.TalkShare
import java.time.DayOfWeek
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

enum class Tile { HOURS, CALLS, LONGEST, AVERAGE, BUSIEST, LISTENER }

// Only numbers and calendar values: a month card can never carry a name, number or file name
data class MonthlyStats(
    val month: YearMonth,
    val totalMs: Long,
    val calls: Int,
    val incoming: Int,
    val outgoing: Int,
    val longestMs: Long,
    val averageMs: Long,
    val busiestDay: DayOfWeek?,
    val listenerCalls: Int,
    val callsWithShare: Int,
    val averageSharePercent: Int?,
) {
    val isEmpty: Boolean get() = calls == 0

    fun tiles(): List<Tile> = buildList {
        add(Tile.HOURS)
        add(Tile.CALLS)
        add(Tile.LONGEST)
        add(Tile.AVERAGE)
        add(Tile.BUSIEST)
        if (callsWithShare > 0) add(Tile.LISTENER)
    }

    companion object {
        const val MIN_CALLS_FOR_AVERAGE_SHARE = 3

        fun of(recordings: List<Recording>, month: YearMonth, zone: ZoneId): MonthlyStats {
            val inMonth = recordings.filter { YearMonth.from(Instant.ofEpochMilli(it.startedAt).atZone(zone)) == month }
            val total = inMonth.sumOf { it.durationMs }
            val byDay = inMonth.groupBy { Instant.ofEpochMilli(it.startedAt).atZone(zone).dayOfWeek }
            val busiest = byDay.entries
                .sortedWith(
                    compareByDescending<Map.Entry<DayOfWeek, List<Recording>>> { it.value.size }
                        .thenByDescending { e -> e.value.sumOf { it.durationMs } }
                        .thenBy { it.key.value },
                )
                .firstOrNull()?.key
            val shares = inMonth.mapNotNull { TalkShare.of(it.youSpeechMs, it.themSpeechMs) }
            return MonthlyStats(
                month = month,
                totalMs = total,
                calls = inMonth.size,
                incoming = inMonth.count { it.direction == Direction.INCOMING },
                outgoing = inMonth.count { it.direction == Direction.OUTGOING },
                longestMs = inMonth.maxOfOrNull { it.durationMs } ?: 0L,
                averageMs = if (inMonth.isEmpty()) 0L else total / inMonth.size,
                busiestDay = busiest,
                listenerCalls = shares.count { it.mood == TalkMood.LISTENER },
                callsWithShare = shares.size,
                averageSharePercent = if (shares.size >= MIN_CALLS_FOR_AVERAGE_SHARE) {
                    Math.round(shares.sumOf { it.percent } / shares.size.toDouble()).toInt()
                } else {
                    null
                },
            )
        }
    }
}
