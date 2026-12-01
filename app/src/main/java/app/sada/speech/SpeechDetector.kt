package app.sada.speech

import kotlin.math.max

data class Segment(val startMs: Long, val endMs: Long) {
    val durationMs: Long get() = endMs - startMs
}

object SpeechDetector {
    const val BIN_MS = 50
    const val SILENCE_DB = -100f
    const val MIN_THRESHOLD_DB = -45f
    const val FLOOR_MARGIN_DB = 10f
    const val HOLD_MS = 300
    const val MIN_SEGMENT_MS = 200

    // Even steady talk has short gaps between words, so a tenth of the bins sits at the noise floor
    private const val FLOOR_PERCENTILE = 0.1

    fun detect(levels: FloatArray, binMs: Int = BIN_MS): List<Segment> =
        segments(activeBins(levels, thresholdDb(levels)), binMs)

    fun noiseFloorDb(levels: FloatArray): Float {
        if (levels.isEmpty()) return SILENCE_DB
        val sorted = levels.sortedArray()
        return sorted[((sorted.size - 1) * FLOOR_PERCENTILE).toInt()]
    }

    fun thresholdDb(levels: FloatArray): Float = max(MIN_THRESHOLD_DB, noiseFloorDb(levels) + FLOOR_MARGIN_DB)

    fun activeBins(levels: FloatArray, thresholdDb: Float): BooleanArray =
        BooleanArray(levels.size) { levels[it] > thresholdDb }

    // Pauses up to the hold join their neighbours first, so a short syllable next to others is kept
    fun segments(active: BooleanArray, binMs: Int = BIN_MS): List<Segment> {
        val holdBins = HOLD_MS / binMs
        val minBins = MIN_SEGMENT_MS / binMs
        val runs = mutableListOf<IntArray>()
        var start = -1
        for (i in 0..active.size) {
            val on = i < active.size && active[i]
            if (on && start < 0) start = i
            if (!on && start >= 0) {
                val last = runs.lastOrNull()
                if (last != null && start - last[1] <= holdBins) last[1] = i else runs += intArrayOf(start, i)
                start = -1
            }
        }
        return runs
            .filter { it[1] - it[0] >= minBins }
            .map { Segment(it[0].toLong() * binMs, it[1].toLong() * binMs) }
    }

    fun speechMs(segments: List<Segment>): Long = segments.sumOf { it.durationMs }
}
