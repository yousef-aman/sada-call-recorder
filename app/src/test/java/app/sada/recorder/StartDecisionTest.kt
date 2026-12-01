package app.sada.recorder

import app.sada.recorder.EngineStartResult.DEV_OPTIONS_OFF
import app.sada.recorder.EngineStartResult.IN_CALL
import app.sada.recorder.EngineStartResult.NOT_PAIRED
import app.sada.recorder.EngineStartResult.NO_WIFI
import app.sada.recorder.EngineStartResult.RUNNING
import app.sada.recorder.EngineStartResult.USB_DEBUGGING_OFF
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StartDecisionTest {
    // Everything ready, engine stopped, no pending hold
    private val ready = StartFacts(
        running = false,
        developerOptions = true,
        paired = true,
        wifi = true,
        inCall = false,
        engineRecording = false,
        adbEnabled = true,
        hasSecureSettings = true,
        claimed = false,
        wirelessOn = false,
        trigger = EngineStartTrigger.APP,
    )

    // Pending hold and Wireless debugging on: every early exit must turn it off
    private val claimedOn = ready.copy(claimed = true, wirelessOn = true)

    @Test
    fun everythingReadyGoesOnToStartTheDaemon() {
        val decision = EngineStartPlan.decide(ready)
        assertNull(decision.exit)
        assertFalse(decision.cleanUp)
        assertFalse(decision.turnOnUsb)
    }

    @Test
    fun aRunningEngineExitsFirst() {
        val facts = ready.copy(running = true, developerOptions = false, paired = false, wifi = false, inCall = true)
        assertEquals(RUNNING, EngineStartPlan.decide(facts).exit)
    }

    @Test
    fun preconditionsExitInOrder() {
        assertEquals(DEV_OPTIONS_OFF, EngineStartPlan.decide(ready.copy(developerOptions = false, paired = false)).exit)
        assertEquals(NOT_PAIRED, EngineStartPlan.decide(ready.copy(paired = false, wifi = false)).exit)
        assertEquals(NO_WIFI, EngineStartPlan.decide(ready.copy(wifi = false, inCall = true)).exit)
    }

    @Test
    fun aCallDefersAnyStartButTheCallsOwn() {
        assertEquals(IN_CALL, EngineStartPlan.decide(ready.copy(inCall = true)).exit)
        assertNull(EngineStartPlan.decide(ready.copy(inCall = true, trigger = EngineStartTrigger.CALL)).exit)
    }

    @Test
    fun aRecordingEngineIsNeverReplacedEvenByTheCall() {
        assertEquals(IN_CALL, EngineStartPlan.decide(ready.copy(engineRecording = true)).exit)
        val call = ready.copy(inCall = true, engineRecording = true, trigger = EngineStartTrigger.CALL)
        assertEquals(IN_CALL, EngineStartPlan.decide(call).exit)
    }

    @Test
    fun usbDebuggingIsTurnedOnWithThePermissionOrReportedWithout() {
        val turnOn = EngineStartPlan.decide(ready.copy(adbEnabled = false))
        assertNull(turnOn.exit)
        assertTrue(turnOn.turnOnUsb)
        val missing = EngineStartPlan.decide(ready.copy(adbEnabled = false, hasSecureSettings = false))
        assertEquals(USB_DEBUGGING_OFF, missing.exit)
        assertFalse(missing.turnOnUsb)
    }

    @Test
    fun everyEarlyExitTurnsOffAClaimedWirelessDebugging() {
        val exits = mapOf(
            RUNNING to claimedOn.copy(running = true),
            DEV_OPTIONS_OFF to claimedOn.copy(developerOptions = false),
            NOT_PAIRED to claimedOn.copy(paired = false),
            NO_WIFI to claimedOn.copy(wifi = false),
            IN_CALL to claimedOn.copy(inCall = true),
        )
        for ((exit, facts) in exits) {
            val decision = EngineStartPlan.decide(facts)
            assertEquals(exit, decision.exit)
            assertTrue("$exit should clean up", decision.cleanUp)
        }
        val recording = EngineStartPlan.decide(claimedOn.copy(engineRecording = true))
        assertEquals(IN_CALL, recording.exit)
        assertTrue(recording.cleanUp)
    }

    @Test
    fun cleanupAlsoTriesToKeepAdbdUpThroughUsbDebugging() {
        val decision = EngineStartPlan.decide(claimedOn.copy(running = true, adbEnabled = false))
        assertEquals(RUNNING, decision.exit)
        assertTrue(decision.cleanUp)
        assertTrue(decision.turnOnUsb)
    }

    @Test
    fun noCleanupWithoutAClaimThePermissionOrWirelessDebuggingOn() {
        for (facts in listOf(
            claimedOn.copy(running = true, claimed = false),
            claimedOn.copy(running = true, wirelessOn = false),
            claimedOn.copy(running = true, hasSecureSettings = false),
        )) {
            assertFalse(EngineStartPlan.decide(facts).cleanUp)
        }
    }

    @Test
    fun goingOnToStartLeavesTheClaimToTheStartsOwnCleanup() {
        val decision = EngineStartPlan.decide(claimedOn)
        assertNull(decision.exit)
        assertFalse(decision.cleanUp)
    }
}
