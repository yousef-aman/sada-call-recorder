package app.sada.ui.player

import app.sada.speech.Segment
import kotlin.math.roundToLong

object LaneTap {
    fun msAt(x: Float, width: Float, durationMs: Long): Long {
        if (width <= 0f) return 0
        return (x / width * durationMs).roundToLong().coerceIn(0, durationMs)
    }

    fun seekTarget(segments: List<Segment>, tapMs: Long, toleranceMs: Long): Long =
        segments
            .filter { tapMs >= it.startMs - toleranceMs && tapMs <= it.endMs + toleranceMs }
            .minByOrNull { distance(it, tapMs) }
            ?.startMs
            ?: tapMs

    private fun distance(segment: Segment, ms: Long): Long = when {
        ms < segment.startMs -> segment.startMs - ms
        ms > segment.endMs -> ms - segment.endMs
        else -> 0
    }
}
