package app.sada.shell

class PushThrottle(private val minIntervalMs: Long) {
    private var lastPushAt: Long? = null

    fun delayBefore(now: Long): Long = lastPushAt?.let { (it + minIntervalMs - now).coerceAtLeast(0) } ?: 0

    fun pushed(at: Long) {
        lastPushAt = at
    }
}
