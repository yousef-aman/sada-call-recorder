package app.sada.speech

import kotlin.math.roundToInt

enum class TalkMood(val emoji: String) {
    LISTENER("👂"),
    BALANCED("⚖️"),
    DOMINANT("😄"),
}

data class TalkShare(val percent: Int, val mood: TalkMood) {
    companion object {
        const val MIN_TOTAL_MS = 5_000L
        const val LISTENER_BELOW = 35
        const val DOMINANT_ABOVE = 65

        fun of(youMs: Long?, themMs: Long?): TalkShare? {
            if (youMs == null || themMs == null || youMs < 0 || themMs < 0) return null
            val total = youMs + themMs
            if (total < MIN_TOTAL_MS) return null
            // The mood follows the shown number, so 34.6% shown as 35% isn't called a listener
            val percent = (youMs * 100.0 / total).roundToInt()
            val mood = when {
                percent < LISTENER_BELOW -> TalkMood.LISTENER
                percent > DOMINANT_ABOVE -> TalkMood.DOMINANT
                else -> TalkMood.BALANCED
            }
            return TalkShare(percent, mood)
        }
    }
}
