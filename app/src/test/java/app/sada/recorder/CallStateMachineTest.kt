package app.sada.recorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallStateMachineTest {
    private val table = mapOf(
        (CallPhase.IDLE to PhoneEvent.RINGING) to (CallPhase.RINGING to CallAction.ARM),
        (CallPhase.IDLE to PhoneEvent.OFFHOOK) to (CallPhase.IN_CALL to CallAction.START),
        (CallPhase.IDLE to PhoneEvent.IDLE) to (CallPhase.IDLE to CallAction.NONE),
        (CallPhase.RINGING to PhoneEvent.RINGING) to (CallPhase.RINGING to CallAction.NONE),
        (CallPhase.RINGING to PhoneEvent.OFFHOOK) to (CallPhase.IN_CALL to CallAction.START),
        (CallPhase.RINGING to PhoneEvent.IDLE) to (CallPhase.IDLE to CallAction.NONE),
        (CallPhase.IN_CALL to PhoneEvent.RINGING) to (CallPhase.IN_CALL to CallAction.NONE),
        (CallPhase.IN_CALL to PhoneEvent.OFFHOOK) to (CallPhase.IN_CALL to CallAction.NONE),
        (CallPhase.IN_CALL to PhoneEvent.IDLE) to (CallPhase.IDLE to CallAction.STOP),
    )

    @Test
    fun tableCoversEveryPhaseAndEvent() {
        assertEquals(CallPhase.entries.size * PhoneEvent.entries.size, table.size)
    }

    @Test
    fun everyPhaseAndEventFollowsTheDesignTable() {
        for ((input, expected) in table) {
            assertEquals("$input", expected, CallStateMachine.next(input.first, input.second))
        }
    }

    @Test
    fun duplicatedBroadcastsTriggerEachActionOnce() {
        val events = listOf(
            PhoneEvent.RINGING, PhoneEvent.RINGING, PhoneEvent.OFFHOOK,
            PhoneEvent.OFFHOOK, PhoneEvent.IDLE, PhoneEvent.IDLE,
        )
        var phase = CallPhase.IDLE
        val actions = events.map { event ->
            val (next, action) = CallStateMachine.next(phase, event)
            phase = next
            action
        }
        assertEquals(
            listOf(CallAction.ARM, CallAction.NONE, CallAction.START, CallAction.NONE, CallAction.STOP, CallAction.NONE),
            actions,
        )
        assertEquals(CallPhase.IDLE, phase)
    }

    @Test
    fun aCallThatRingsWhileTheLastOneSavesGetsTheArmedNoticeBack() {
        assertTrue(StopNotice.showsArmed(phase = CallPhase.IDLE, newerEventPending = true))
        assertTrue(StopNotice.showsArmed(phase = CallPhase.RINGING, newerEventPending = false))
        assertTrue(StopNotice.showsArmed(phase = CallPhase.IN_CALL, newerEventPending = false))
        assertFalse(StopNotice.showsArmed(phase = CallPhase.IDLE, newerEventPending = false))
    }

    @Test
    fun aNewerEventIsPendingWhenTheLastStartIdIsNotTheHandledOne() {
        assertTrue(StopNotice.newerEventPending(handledStartId = 3, lastStartId = 4))
        assertFalse(StopNotice.newerEventPending(handledStartId = 4, lastStartId = 4))
    }

    @Test
    fun telephonyStatesMapToEvents() {
        assertEquals(PhoneEvent.RINGING, CallStateMachine.eventOf("RINGING"))
        assertEquals(PhoneEvent.OFFHOOK, CallStateMachine.eventOf("OFFHOOK"))
        assertEquals(PhoneEvent.IDLE, CallStateMachine.eventOf("IDLE"))
    }

    @Test
    fun missingOrUnknownStateHasNoEvent() {
        assertNull(CallStateMachine.eventOf(null))
        assertNull(CallStateMachine.eventOf("X"))
    }
}
