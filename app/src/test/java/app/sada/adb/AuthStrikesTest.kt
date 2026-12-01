package app.sada.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthStrikesTest {
    @Test
    fun oneRejectionIsNotEnoughToUnpair() {
        val strikes = AuthStrikes.afterRejection(0)
        assertEquals(1, strikes)
        assertFalse(AuthStrikes.unpairs(strikes))
    }

    @Test
    fun twoRejectionsInARowUnpair() {
        val strikes = AuthStrikes.afterRejection(AuthStrikes.afterRejection(0))
        assertEquals(2, strikes)
        assertTrue(AuthStrikes.unpairs(strikes))
    }

    @Test
    fun aSuccessfulConnectStartsTheCountAgain() {
        var strikes = AuthStrikes.afterRejection(0)
        strikes = AuthStrikes.afterSuccess()
        strikes = AuthStrikes.afterRejection(strikes)
        assertFalse(AuthStrikes.unpairs(strikes))
    }

    @Test
    fun aCorruptStoredCountStillCountsUp() {
        assertEquals(1, AuthStrikes.afterRejection(-3))
    }
}
