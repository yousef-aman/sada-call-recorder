package app.sada.ui.lock

object LockPolicy {
    const val GRACE_MS = 30_000L

    fun shouldLock(enabled: Boolean, coldStart: Boolean, stoppedAtMs: Long?, nowMs: Long): Boolean = when {
        !enabled -> false
        coldStart -> true
        stoppedAtMs == null -> false
        else -> nowMs - stoppedAtMs >= GRACE_MS
    }

    // A recreated activity never saw the stop, so the time saved by the instance it replaces counts
    fun shouldLockOnCreate(
        enabled: Boolean,
        coldStart: Boolean,
        savedLocked: Boolean,
        savedStoppedAtMs: Long?,
        nowMs: Long,
    ): Boolean = savedLocked || shouldLock(enabled, coldStart, savedStoppedAtMs, nowMs)
}
