package app.sada.recorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class RecorderStatusTest {
    @Test
    fun knownStartCodesMapToTheirStatus() {
        assertEquals(RecorderStatus.OK, RecorderStatus.fromStartCode(0))
        assertEquals(RecorderStatus.ALREADY_RECORDING, RecorderStatus.fromStartCode(1))
        assertEquals(RecorderStatus.SERVER_FAILED, RecorderStatus.fromStartCode(2))
        assertEquals(RecorderStatus.NO_AUDIO, RecorderStatus.fromStartCode(3))
    }

    @Test
    fun unknownStartCodeIsServerFailure() {
        assertEquals(RecorderStatus.SERVER_FAILED, RecorderStatus.fromStartCode(99))
    }

    @Test
    fun anyReplyFromTheEngineMeansItIsRunning() {
        for (code in -1..10) {
            assertNotEquals("$code", RecorderStatus.ENGINE_NOT_RUNNING, RecorderStatus.fromStartCode(code))
        }
    }
}
