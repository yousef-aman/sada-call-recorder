package app.sada.recorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LateEngineTest {
    @Test
    fun aStartInFlightIsAwaitedRatherThanDoubled() {
        assertEquals(LateEngine.Step.AWAIT, LateEngine.beforeWait(startInFlight = true, alreadyStarted = false))
        assertEquals(LateEngine.Step.AWAIT, LateEngine.beforeWait(startInFlight = true, alreadyStarted = true))
    }

    @Test
    fun withNothingInFlightTheCallStartsTheEngineOnce() {
        assertEquals(LateEngine.Step.START, LateEngine.beforeWait(startInFlight = false, alreadyStarted = false))
        assertEquals(LateEngine.Step.GIVE_UP, LateEngine.beforeWait(startInFlight = false, alreadyStarted = true))
    }

    @Test
    fun aRunningEngineIsRetriedOnlyWhileTheCallIsUp() {
        assertEquals(LateEngine.Next.RETRY, LateEngine.afterWait(EngineStartResult.RUNNING, newerEvent = false, alreadyStarted = false))
        assertEquals(LateEngine.Next.RETRY, LateEngine.afterWait(EngineStartResult.RUNNING, newerEvent = false, alreadyStarted = true))
        assertEquals(LateEngine.Next.GIVE_UP, LateEngine.afterWait(EngineStartResult.RUNNING, newerEvent = true, alreadyStarted = false))
    }

    @Test
    fun aStartDeferredForTheCallLeadsToTheCallsOwnStart() {
        assertEquals(LateEngine.Next.AGAIN, LateEngine.afterWait(EngineStartResult.IN_CALL, newerEvent = false, alreadyStarted = false))
        assertEquals(LateEngine.Next.AGAIN, LateEngine.afterWait(EngineStartResult.IN_CALL, newerEvent = false, alreadyStarted = true))
        assertEquals(LateEngine.Next.GIVE_UP, LateEngine.afterWait(EngineStartResult.IN_CALL, newerEvent = true, alreadyStarted = false))
    }

    @Test
    fun anotherStartThatFailedForAPassingReasonGetsOneOwnAttempt() {
        for (result in listOf(EngineStartResult.FAILED, EngineStartResult.PORT_NOT_FOUND, EngineStartResult.NO_WIFI)) {
            assertEquals(result.name, LateEngine.Next.AGAIN, LateEngine.afterWait(result, newerEvent = false, alreadyStarted = false))
            assertEquals(result.name, LateEngine.Next.GIVE_UP, LateEngine.afterWait(result, newerEvent = false, alreadyStarted = true))
        }
    }

    @Test
    fun resultsThatNeedTheUserGiveUp() {
        val needsUser = listOf(
            EngineStartResult.DEV_OPTIONS_OFF,
            EngineStartResult.USB_DEBUGGING_OFF,
            EngineStartResult.NOT_PAIRED,
            EngineStartResult.WIRELESS_DEBUGGING_OFF,
        )
        for (result in needsUser) {
            assertEquals(result.name, LateEngine.Next.GIVE_UP, LateEngine.afterWait(result, newerEvent = false, alreadyStarted = false))
        }
        assertEquals(LateEngine.Next.GIVE_UP, LateEngine.afterWait(null, newerEvent = false, alreadyStarted = true))
    }

    @Test
    fun anyEventButADuplicateOffhookEndsTheWait() {
        // Android sends PHONE_STATE twice to holders of READ_CALL_LOG, so a repeated OFFHOOK isn't a new call
        assertFalse(LateEngine.endsWait(PhoneEvent.OFFHOOK))
        assertTrue(LateEngine.endsWait(PhoneEvent.IDLE))
        assertTrue(LateEngine.endsWait(PhoneEvent.RINGING))
    }

    @Test
    fun aFailedServerIsRetriedOnlyWhenTheEngineStillAnswers() {
        assertNull(LateEngine.afterServerFailure(RecorderStatus.OK))
    }

    @Test
    fun aStoppedEngineIsNotHiddenBehindTheServerFailure() {
        assertEquals(RecorderStatus.ENGINE_NOT_RUNNING, LateEngine.afterServerFailure(RecorderStatus.ENGINE_NOT_RUNNING))
    }
}
