package app.sada.recorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FailureReasonTest {
    @Test
    fun stoppedEngineKeepsItsReason() {
        assertEquals(FailureReason.ENGINE_NOT_RUNNING, FailureReason.of(RecorderStatus.ENGINE_NOT_RUNNING))
    }

    @Test
    fun otherFailuresAreEngineErrors() {
        for (status in listOf(
            RecorderStatus.SERVER_FAILED,
            RecorderStatus.NO_AUDIO,
            RecorderStatus.ALREADY_RECORDING,
        )) {
            assertEquals("$status", FailureReason.ENGINE, FailureReason.of(status))
        }
    }

    @Test
    fun emptyRecordingAfterARealCallIsAnEngineFailure() {
        assertEquals(FailureReason.ENGINE, FailureReason.ofStop(durationMs = -1, callMs = 2000))
        assertEquals(FailureReason.ENGINE, FailureReason.ofStop(durationMs = 0, callMs = 60_000))
    }

    @Test
    fun instantHangUpIsNotReported() {
        assertNull(FailureReason.ofStop(durationMs = -1, callMs = 1999))
        assertNull(FailureReason.ofStop(durationMs = 0, callMs = 0))
    }

    @Test
    fun recordingWithAudioIsNotReported() {
        assertNull(FailureReason.ofStop(durationMs = 1, callMs = 2000))
        assertNull(FailureReason.ofStop(durationMs = 59_000, callMs = 60_000))
    }

    @Test
    fun onlyABlockedOffhookIsReported() {
        assertEquals(FailureReason.BACKGROUND_START, FailureReason.ofBlockedStart(PhoneEvent.OFFHOOK))
        assertNull(FailureReason.ofBlockedStart(PhoneEvent.RINGING))
        assertNull(FailureReason.ofBlockedStart(PhoneEvent.IDLE))
    }
}
