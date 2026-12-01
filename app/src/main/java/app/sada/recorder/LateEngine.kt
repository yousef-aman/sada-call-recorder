package app.sada.recorder

// A call began while the engine was stopped or starting: a late recording beats a lost call
object LateEngine {
    enum class Step { AWAIT, START, GIVE_UP }

    enum class Next { RETRY, AGAIN, GIVE_UP }

    const val WAIT_MS = 25_000L

    fun beforeWait(startInFlight: Boolean, alreadyStarted: Boolean): Step = when {
        startInFlight -> Step.AWAIT
        !alreadyStarted -> Step.START
        else -> Step.GIVE_UP
    }

    // IDLE or a new ring after OFFHOOK means the call ended; a repeated OFFHOOK is a double broadcast, not a new call
    fun endsWait(event: PhoneEvent): Boolean = event != PhoneEvent.OFFHOOK

    // newerEvent: an event that ends the wait arrived after OFFHOOK, so the late recording may land in the previous call's file
    fun afterWait(result: EngineStartResult?, newerEvent: Boolean, alreadyStarted: Boolean): Next = when {
        newerEvent || result == null -> Next.GIVE_UP
        result == EngineStartResult.RUNNING -> Next.RETRY
        // An earlier start was deferred because of this very call, so request a start in the call's name
        result == EngineStartResult.IN_CALL -> Next.AGAIN
        // Someone else's start failed for a transient reason, so the call gets one attempt of its own
        EngineStartPlan.offersRetry(result) && !alreadyStarted -> Next.AGAIN
        else -> Next.GIVE_UP
    }

    // null means retry; otherwise this is the real state, which SERVER_FAILED must not hide
    fun afterServerFailure(connect: RecorderStatus): RecorderStatus? = if (connect == RecorderStatus.OK) null else connect
}
