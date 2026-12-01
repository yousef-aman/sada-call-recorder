package app.sada.recorder

enum class CallPhase { IDLE, RINGING, IN_CALL }

enum class PhoneEvent { RINGING, OFFHOOK, IDLE }

enum class CallAction { NONE, ARM, START, STOP }

object CallStateMachine {
    fun next(phase: CallPhase, event: PhoneEvent): Pair<CallPhase, CallAction> = when {
        phase == CallPhase.IDLE && event == PhoneEvent.RINGING -> CallPhase.RINGING to CallAction.ARM
        phase != CallPhase.IN_CALL && event == PhoneEvent.OFFHOOK -> CallPhase.IN_CALL to CallAction.START
        phase == CallPhase.RINGING && event == PhoneEvent.IDLE -> CallPhase.IDLE to CallAction.NONE
        phase == CallPhase.IN_CALL && event == PhoneEvent.IDLE -> CallPhase.IDLE to CallAction.STOP
        else -> phase to CallAction.NONE
    }

    // TelephonyManager.EXTRA_STATE_* values are computed at runtime so they aren't inlined, and are null in JVM tests
    fun eventOf(telephonyState: String?): PhoneEvent? = when (telephonyState) {
        "RINGING" -> PhoneEvent.RINGING
        "OFFHOOK" -> PhoneEvent.OFFHOOK
        "IDLE" -> PhoneEvent.IDLE
        else -> null
    }
}

// A newer event that arrived while saving re-posted the "Recording" notification, so the ready notification is posted again afterwards
object StopNotice {
    fun showsArmed(phase: CallPhase, newerEventPending: Boolean): Boolean = phase != CallPhase.IDLE || newerEventPending

    fun newerEventPending(handledStartId: Int, lastStartId: Int): Boolean = handledStartId != lastStartId
}

class NumberTracker {
    var current: String? = null
        private set

    fun offer(number: String?) {
        if (!number.isNullOrBlank()) current = number
    }

    fun reset() {
        current = null
    }
}
