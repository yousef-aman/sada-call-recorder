package app.sada.recorder

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrphanSessionTest {
    @Test
    fun busyEngineWithoutOurRecordingIsReclaimed() {
        assertTrue(OrphanSession.shouldReclaim(RecorderStatus.ALREADY_RECORDING, ownRecording = false))
    }

    @Test
    fun ourOwnRecordingIsNeverStopped() {
        assertFalse(OrphanSession.shouldReclaim(RecorderStatus.ALREADY_RECORDING, ownRecording = true))
    }

    @Test
    fun otherStatusesAreLeftAlone() {
        for (status in RecorderStatus.entries - RecorderStatus.ALREADY_RECORDING) {
            assertFalse("$status", OrphanSession.shouldReclaim(status, ownRecording = false))
        }
    }
}
