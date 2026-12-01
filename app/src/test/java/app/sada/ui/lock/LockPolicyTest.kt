package app.sada.ui.lock

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockPolicyTest {
    @Test
    fun disabledNeverLocks() {
        assertFalse(LockPolicy.shouldLock(enabled = false, coldStart = true, stoppedAtMs = 0, nowMs = 100_000))
    }

    @Test
    fun coldStartLocks() {
        assertTrue(LockPolicy.shouldLock(enabled = true, coldStart = true, stoppedAtMs = null, nowMs = 1_000))
    }

    @Test
    fun shortStopDoesNotLock() {
        assertFalse(LockPolicy.shouldLock(enabled = true, coldStart = false, stoppedAtMs = 10_000, nowMs = 39_999))
    }

    @Test
    fun stopOfThirtySecondsLocks() {
        assertTrue(LockPolicy.shouldLock(enabled = true, coldStart = false, stoppedAtMs = 10_000, nowMs = 40_000))
    }

    @Test
    fun noStopRecordedDoesNotLock() {
        assertFalse(LockPolicy.shouldLock(enabled = true, coldStart = false, stoppedAtMs = null, nowMs = 500_000))
    }

    @Test
    fun recreationAfterThirtySecondsInTheBackgroundLocks() {
        assertTrue(recreated(savedStoppedAtMs = 10_000, nowMs = 40_000))
    }

    @Test
    fun recreationWithinTheGraceDoesNotLock() {
        assertFalse(recreated(savedStoppedAtMs = 10_000, nowMs = 39_999))
    }

    @Test
    fun rotationWhileVisibleDoesNotLock() {
        assertFalse(recreated(savedStoppedAtMs = 50_000, nowMs = 50_020))
    }

    @Test
    fun recreationWithoutASavedStopDoesNotLock() {
        assertFalse(recreated(savedStoppedAtMs = null, nowMs = 500_000))
    }

    @Test
    fun recreationKeepsASavedLock() {
        assertTrue(recreated(savedStoppedAtMs = null, nowMs = 1_000, savedLocked = true))
    }

    @Test
    fun recreationWithTheLockOffDoesNotLock() {
        assertFalse(recreated(savedStoppedAtMs = 10_000, nowMs = 500_000, enabled = false))
    }

    @Test
    fun coldStartLocksEvenWithASavedState() {
        assertTrue(LockPolicy.shouldLockOnCreate(true, coldStart = true, savedLocked = false, savedStoppedAtMs = null, nowMs = 1_000))
    }

    private fun recreated(savedStoppedAtMs: Long?, nowMs: Long, savedLocked: Boolean = false, enabled: Boolean = true) =
        LockPolicy.shouldLockOnCreate(enabled, coldStart = false, savedLocked, savedStoppedAtMs, nowMs)
}
