package app.sada.ui.list

object MarathonCall {
    const val THRESHOLD_MS = 60 * 60 * 1000L

    fun isMarathon(durationMs: Long): Boolean = durationMs >= THRESHOLD_MS
}
