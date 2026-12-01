package app.sada.ui.setup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupStatusTest {
    private fun status(done: Int) = SetupStatus(
        permissionsGranted = done > 0,
        batteryExempt = done > 1,
        developerOptions = done > 2,
        usbDebugging = done > 2,
        paired = done > 3,
        engineRunning = done > 4,
    )

    @Test
    fun stepsComeInTheDesignOrder() {
        assertEquals(
            listOf(SetupStep.PERMISSIONS, SetupStep.BATTERY, SetupStep.DEVELOPER_OPTIONS, SetupStep.PAIRING, SetupStep.ENGINE),
            SetupStep.entries,
        )
    }

    @Test
    fun eachDonePrefixMovesToTheNextStep() {
        SetupStep.entries.forEachIndexed { index, step ->
            val status = status(done = index)
            assertEquals("done=$index", step, status.currentStep)
            assertFalse("done=$index", status.complete)
        }
    }

    @Test
    fun everythingDoneIsComplete() {
        val status = status(done = 5)
        assertNull(status.currentStep)
        assertTrue(status.complete)
        SetupStep.entries.forEach { assertTrue(it.name, status.isDone(it)) }
    }

    @Test
    fun firstIncompleteStepWinsEvenWhenLaterOnesAreDone() {
        for (missing in SetupStep.entries) {
            val status = SetupStatus(
                permissionsGranted = missing != SetupStep.PERMISSIONS,
                batteryExempt = missing != SetupStep.BATTERY,
                developerOptions = missing != SetupStep.DEVELOPER_OPTIONS,
                usbDebugging = true,
                paired = missing != SetupStep.PAIRING,
                engineRunning = missing != SetupStep.ENGINE,
            )
            assertEquals(missing, status.currentStep)
            assertFalse(missing.name, status.isDone(missing))
            (SetupStep.entries - missing).forEach { assertTrue("$missing/$it", status.isDone(it)) }
        }
    }

    @Test
    fun developerOptionsWithoutUsbDebuggingAreNotDone() {
        // The engine lives in adbd's cgroup, and without USB debugging adbd dies when Wireless debugging is turned off
        val status = status(done = 5).copy(usbDebugging = false)
        assertEquals(SetupStep.DEVELOPER_OPTIONS, status.currentStep)
        assertFalse(status.isDone(SetupStep.DEVELOPER_OPTIONS))
        assertFalse(status.complete)
    }

    @Test
    fun engineDownAloneLeavesSetupIncomplete() {
        val status = status(done = 4)
        assertEquals(SetupStep.ENGINE, status.currentStep)
        assertFalse(status.complete)
    }

    @Test
    fun lostPairingComesBeforeTheEngine() {
        val status = status(done = 5).copy(paired = false, engineRunning = false)
        assertEquals(SetupStep.PAIRING, status.currentStep)
    }
}
