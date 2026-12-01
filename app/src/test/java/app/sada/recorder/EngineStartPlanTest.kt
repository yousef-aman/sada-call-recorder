package app.sada.recorder

import app.sada.recorder.EngineStartResult.DEV_OPTIONS_OFF
import app.sada.recorder.EngineStartResult.FAILED
import app.sada.recorder.EngineStartResult.IN_CALL
import app.sada.recorder.EngineStartResult.NOT_PAIRED
import app.sada.recorder.EngineStartResult.NO_WIFI
import app.sada.recorder.EngineStartResult.PORT_NOT_FOUND
import app.sada.recorder.EngineStartResult.RUNNING
import app.sada.recorder.EngineStartResult.USB_DEBUGGING_OFF
import app.sada.recorder.EngineStartResult.WIRELESS_DEBUGGING_OFF
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineStartPlanTest {
    private val unattended = listOf(
        EngineStartTrigger.BOOT,
        EngineStartTrigger.WIFI,
        EngineStartTrigger.NOTIFICATION,
        EngineStartTrigger.PAIRING,
        EngineStartTrigger.UPDATE,
        EngineStartTrigger.TRUST,
        EngineStartTrigger.AFTER_CALL,
    )

    @Test
    fun togglesWirelessDebuggingOnlyWithThePermissionAndWhileItIsOff() {
        assertTrue(EngineStartPlan.shouldToggleWirelessDebugging(hasSecureSettings = true, wirelessOn = false))
        assertFalse(EngineStartPlan.shouldToggleWirelessDebugging(hasSecureSettings = true, wirelessOn = true))
        assertFalse(EngineStartPlan.shouldToggleWirelessDebugging(hasSecureSettings = false, wirelessOn = false))
        assertFalse(EngineStartPlan.shouldToggleWirelessDebugging(hasSecureSettings = false, wirelessOn = true))
    }

    @Test
    fun preconditionsAreCheckedInOrder() {
        assertEquals(DEV_OPTIONS_OFF, EngineStartPlan.precondition(developerOptions = false, paired = false, wifi = false))
        assertEquals(DEV_OPTIONS_OFF, EngineStartPlan.precondition(developerOptions = false, paired = true, wifi = true))
        assertEquals(NOT_PAIRED, EngineStartPlan.precondition(developerOptions = true, paired = false, wifi = false))
        assertEquals(NOT_PAIRED, EngineStartPlan.precondition(developerOptions = true, paired = false, wifi = true))
        assertEquals(NO_WIFI, EngineStartPlan.precondition(developerOptions = true, paired = true, wifi = false))
        assertNull(EngineStartPlan.precondition(developerOptions = true, paired = true, wifi = true))
    }

    @Test
    fun usbDebuggingIsKeptOnBecauseTheEngineLivesInAdbdsCgroup() {
        assertEquals(EngineStartPlan.Usb.READY, EngineStartPlan.usbDebugging(adbEnabled = true, hasSecureSettings = true))
        assertEquals(EngineStartPlan.Usb.READY, EngineStartPlan.usbDebugging(adbEnabled = true, hasSecureSettings = false))
        assertEquals(EngineStartPlan.Usb.TURN_ON, EngineStartPlan.usbDebugging(adbEnabled = false, hasSecureSettings = true))
        assertEquals(EngineStartPlan.Usb.MISSING, EngineStartPlan.usbDebugging(adbEnabled = false, hasSecureSettings = false))
    }

    @Test
    fun turnsWirelessDebuggingOffWhenThisStartOwnsIt() {
        assertTrue(EngineStartPlan.shouldTurnOffWirelessDebugging(turnedOnNow = true, grantedNow = false, claimedEarlier = false))
        // First start: the user opened it for us, and this start got the permission
        assertTrue(EngineStartPlan.shouldTurnOffWirelessDebugging(turnedOnNow = false, grantedNow = true, claimedEarlier = false))
        assertTrue(EngineStartPlan.shouldTurnOffWirelessDebugging(turnedOnNow = false, grantedNow = false, claimedEarlier = true))
        assertFalse(EngineStartPlan.shouldTurnOffWirelessDebugging(turnedOnNow = false, grantedNow = false, claimedEarlier = false))
    }

    @Test
    fun aClaimLeftByADeadStartIsCleanedUpEvenWhenTheEngineRuns() {
        assertTrue(EngineStartPlan.cleansUpClaim(claimed = true, hasSecureSettings = true, wirelessOn = true))
        assertFalse(EngineStartPlan.cleansUpClaim(claimed = false, hasSecureSettings = true, wirelessOn = true))
        assertFalse(EngineStartPlan.cleansUpClaim(claimed = true, hasSecureSettings = false, wirelessOn = true))
        assertFalse(EngineStartPlan.cleansUpClaim(claimed = true, hasSecureSettings = true, wirelessOn = false))
    }

    @Test
    fun onlyAMissingPortKeepsTheClaimForALaterTrustPrompt() {
        assertTrue(EngineStartPlan.keepsClaim(PORT_NOT_FOUND))
        for (result in EngineStartResult.entries - PORT_NOT_FOUND) {
            assertFalse(result.name, EngineStartPlan.keepsClaim(result))
        }
    }

    @Test
    fun theTrustPromptIsWatchedOnlyWhenSadaItselfAskedForWirelessDebugging() {
        assertTrue(EngineStartPlan.watchesTrustPrompt(PORT_NOT_FOUND, turnedOnByUs = true))
        assertFalse(EngineStartPlan.watchesTrustPrompt(PORT_NOT_FOUND, turnedOnByUs = false))
        for (result in EngineStartResult.entries - PORT_NOT_FOUND) {
            assertFalse(result.name, EngineStartPlan.watchesTrustPrompt(result, turnedOnByUs = true))
        }
    }

    @Test
    fun anUnansweredTrustPromptIsReportedOnlyWhenNobodyIsLooking() {
        for (trigger in unattended) {
            assertTrue(trigger.name, EngineStartPlan.notifiesAfterTrustWatch(trigger))
        }
        assertFalse(EngineStartPlan.notifiesAfterTrustWatch(EngineStartTrigger.APP))
        assertFalse(EngineStartPlan.notifiesAfterTrustWatch(EngineStartTrigger.CALL))
    }

    @Test
    fun aCallDefersEveryStartExceptTheOneTheCallAskedFor() {
        for (trigger in EngineStartTrigger.entries - EngineStartTrigger.CALL) {
            assertTrue(trigger.name, EngineStartPlan.shouldDefer(inCall = true, trigger = trigger))
            assertFalse(trigger.name, EngineStartPlan.shouldDefer(inCall = false, trigger = trigger))
        }
        assertFalse(EngineStartPlan.shouldDefer(inCall = true, trigger = EngineStartTrigger.CALL))
    }

    @Test
    fun onlyADeferredStartWaitsForTheCallToEnd() {
        assertTrue(EngineStartPlan.defersToCallEnd(IN_CALL))
        for (result in EngineStartResult.entries - IN_CALL) {
            assertFalse(result.name, EngineStartPlan.defersToCallEnd(result))
        }
    }

    @Test
    fun aCallThatEndedDuringTheStartGetsOneImmediateRerun() {
        val rerun = EngineStartPlan.afterDeferred(IN_CALL, EngineStartTrigger.UPDATE, inCall = false, retried = false)
        assertEquals(EngineStartPlan.Rerun.NOW, rerun)
        assertEquals(
            EngineStartPlan.Rerun.PARK,
            EngineStartPlan.afterDeferred(IN_CALL, EngineStartTrigger.UPDATE, inCall = true, retried = false),
        )
    }

    @Test
    fun aStartAtIdleThatStillSeesACallRetriesOnceShortlyThenParks() {
        // Call waiting, a held call or a delayed state makes isInCall true at IDLE
        assertEquals(
            EngineStartPlan.Rerun.AFTER_DELAY,
            EngineStartPlan.afterDeferred(IN_CALL, EngineStartTrigger.AFTER_CALL, inCall = true, retried = false),
        )
        assertEquals(
            EngineStartPlan.Rerun.AFTER_DELAY,
            EngineStartPlan.afterDeferred(IN_CALL, EngineStartTrigger.AFTER_CALL, inCall = false, retried = false),
        )
        assertEquals(
            EngineStartPlan.Rerun.PARK,
            EngineStartPlan.afterDeferred(IN_CALL, EngineStartTrigger.AFTER_CALL, inCall = true, retried = true),
        )
    }

    @Test
    fun onlyADeferredStartIsRerun() {
        for (result in EngineStartResult.entries - IN_CALL) {
            for (trigger in EngineStartTrigger.entries) {
                assertEquals(
                    "$result $trigger",
                    EngineStartPlan.Rerun.NONE,
                    EngineStartPlan.afterDeferred(result, trigger, inCall = false, retried = false),
                )
            }
        }
    }

    @Test
    fun theCallsOwnStartWaitsOnlyBrieflyForARecordingEngine() {
        assertEquals(3_000L, EngineStartPlan.recordingWaitMs(EngineStartTrigger.CALL))
        for (trigger in EngineStartTrigger.entries - EngineStartTrigger.CALL) {
            assertEquals(trigger.name, 15_000L, EngineStartPlan.recordingWaitMs(trigger))
        }
    }

    @Test
    fun onlyAnOffToOnFlipWhileTheClaimHoldsCountsAsAllow() {
        assertTrue(EngineStartPlan.trustAllowed(before = false, now = true, claimed = true))
        assertFalse(EngineStartPlan.trustAllowed(before = true, now = true, claimed = true))
        assertFalse(EngineStartPlan.trustAllowed(before = false, now = false, claimed = true))
        assertFalse(EngineStartPlan.trustAllowed(before = false, now = true, claimed = false))
    }

    @Test
    fun waitsForWifiWhenThereIsNoWifiWhateverTheTrigger() {
        for (trigger in EngineStartTrigger.entries) {
            assertTrue(trigger.name, EngineStartPlan.shouldWaitForWifi(NO_WIFI, trigger))
        }
    }

    @Test
    fun aMissingPortWaitsForWifiUnlessWifiItselfTriggeredTheStart() {
        for (trigger in EngineStartTrigger.entries - EngineStartTrigger.WIFI) {
            assertTrue(trigger.name, EngineStartPlan.shouldWaitForWifi(PORT_NOT_FOUND, trigger))
        }
        assertFalse(EngineStartPlan.shouldWaitForWifi(PORT_NOT_FOUND, EngineStartTrigger.WIFI))
    }

    @Test
    fun otherResultsDoNotWaitForWifi() {
        val others = listOf(RUNNING, DEV_OPTIONS_OFF, USB_DEBUGGING_OFF, NOT_PAIRED, WIRELESS_DEBUGGING_OFF, FAILED, IN_CALL)
        for (result in others) {
            for (trigger in EngineStartTrigger.entries) {
                assertFalse("$result $trigger", EngineStartPlan.shouldWaitForWifi(result, trigger))
            }
        }
    }

    @Test
    fun unattendedStartsThatGiveUpTellTheUser() {
        for (trigger in unattended) {
            for (result in listOf(DEV_OPTIONS_OFF, USB_DEBUGGING_OFF, NOT_PAIRED, WIRELESS_DEBUGGING_OFF, FAILED)) {
                assertTrue("$result $trigger", EngineStartPlan.shouldNotifyStopped(result, trigger))
            }
        }
        assertTrue(EngineStartPlan.shouldNotifyStopped(PORT_NOT_FOUND, EngineStartTrigger.WIFI))
    }

    @Test
    fun noStoppedNoticeWhileRunningWaitingDeferredOrWatchedByTheUserOrTheCall() {
        for (trigger in EngineStartTrigger.entries) {
            assertFalse(trigger.name, EngineStartPlan.shouldNotifyStopped(RUNNING, trigger))
            assertFalse(trigger.name, EngineStartPlan.shouldNotifyStopped(NO_WIFI, trigger))
            assertFalse(trigger.name, EngineStartPlan.shouldNotifyStopped(IN_CALL, trigger))
        }
        assertFalse(EngineStartPlan.shouldNotifyStopped(PORT_NOT_FOUND, EngineStartTrigger.BOOT))
        for (result in EngineStartResult.entries) {
            assertFalse(result.name, EngineStartPlan.shouldNotifyStopped(result, EngineStartTrigger.APP))
            // The call-failure notification carries the reason and the start button, so no second notification is added
            assertFalse(result.name, EngineStartPlan.shouldNotifyStopped(result, EngineStartTrigger.CALL))
        }
    }

    @Test
    fun retryIsOfferedOnlyWhereRetryingAloneCanHelp() {
        assertTrue(EngineStartPlan.offersRetry(NO_WIFI))
        assertTrue(EngineStartPlan.offersRetry(PORT_NOT_FOUND))
        assertTrue(EngineStartPlan.offersRetry(FAILED))
        for (result in listOf(RUNNING, DEV_OPTIONS_OFF, USB_DEBUGGING_OFF, NOT_PAIRED, WIRELESS_DEBUGGING_OFF, IN_CALL)) {
            assertFalse(result.name, EngineStartPlan.offersRetry(result))
        }
    }

    @Test
    fun appOpenStartsAtMostOncePerProcess() {
        assertTrue(EngineStartPlan.shouldStartOnAppOpen(triedThisProcess = false, lastPortNotFoundAt = 0, now = NOW))
        assertFalse(EngineStartPlan.shouldStartOnAppOpen(triedThisProcess = true, lastPortNotFoundAt = 0, now = NOW))
    }

    @Test
    fun appOpenSkipsAMissingPortFromTheLastFiveMinutes() {
        val minute = 60_000L
        assertFalse(EngineStartPlan.shouldStartOnAppOpen(false, lastPortNotFoundAt = NOW - minute, now = NOW))
        assertFalse(EngineStartPlan.shouldStartOnAppOpen(false, lastPortNotFoundAt = NOW - 5 * minute + 1, now = NOW))
        assertTrue(EngineStartPlan.shouldStartOnAppOpen(false, lastPortNotFoundAt = NOW - 5 * minute, now = NOW))
        // A clock set backwards must not block starting forever
        assertTrue(EngineStartPlan.shouldStartOnAppOpen(false, lastPortNotFoundAt = NOW + minute, now = NOW))
    }

    @Test
    fun triggerSurvivesTheIntentRoundTrip() {
        for (trigger in EngineStartTrigger.entries) {
            assertEquals(trigger, EngineStartTrigger.of(trigger.name))
        }
        assertEquals(EngineStartTrigger.APP, EngineStartTrigger.of(null))
        assertEquals(EngineStartTrigger.APP, EngineStartTrigger.of("REBOOT"))
    }

    private companion object {
        const val NOW = 1_764_460_800_000L
    }
}
