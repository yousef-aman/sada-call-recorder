package app.sada.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.EOFException
import java.net.ConnectException
import java.net.SocketTimeoutException

class AuthStrikeCounterTest {
    private class FakeStore(var strikes: Int = 0) : StrikeStore {
        val writes = mutableListOf<Pair<Int, Boolean>>()

        override fun read(): Int = strikes

        override fun write(strikes: Int, durable: Boolean) {
            this.strikes = strikes
            writes += strikes to durable
        }
    }

    private fun rejection() = AdbAuthException(EOFException())

    @Test
    fun aRejectionIsCommittedAtOnceAndDoesNotUnpairAlone() {
        val store = FakeStore()
        assertFalse(AuthStrikeCounter(store).onFailure(rejection()))
        assertEquals(listOf(1 to true), store.writes)
    }

    @Test
    fun theSecondRejectionInARowUnpairs() {
        val store = FakeStore()
        val counter = AuthStrikeCounter(store)
        counter.onFailure(rejection())
        assertTrue(counter.onFailure(rejection()))
        assertEquals(2, store.strikes)
    }

    @Test
    fun aRejectionSurvivesANewCounterOverTheSameStore() {
        val store = FakeStore()
        AuthStrikeCounter(store).onFailure(rejection())
        assertTrue(AuthStrikeCounter(store).onFailure(rejection()))
    }

    @Test
    fun aSuccessfulConnectResetsTheCount() {
        val store = FakeStore(strikes = 1)
        val counter = AuthStrikeCounter(store)
        counter.onConnected()
        assertEquals(0, store.strikes)
        assertFalse(counter.onFailure(rejection()))
    }

    @Test
    fun aConnectWithNothingToResetWritesNothing() {
        val store = FakeStore()
        AuthStrikeCounter(store).onConnected()
        assertTrue(store.writes.isEmpty())
    }

    @Test
    fun pairingResetsTheCountDurably() {
        val store = FakeStore(strikes = 1)
        AuthStrikeCounter(store).onPaired()
        assertEquals(listOf(0 to true), store.writes)
    }

    @Test
    fun anUnreadableKeyUnpairsAtOnceWithoutCounting() {
        val store = FakeStore()
        assertTrue(AuthStrikeCounter(store).onFailure(AdbKeyException(IllegalStateException())))
        assertTrue(store.writes.isEmpty())
    }

    @Test
    fun networkErrorsNeitherCountNorUnpair() {
        val store = FakeStore(strikes = 1)
        val counter = AuthStrikeCounter(store)
        assertFalse(counter.onFailure(ConnectException()))
        assertFalse(counter.onFailure(SocketTimeoutException()))
        assertEquals(1, store.strikes)
        assertTrue(store.writes.isEmpty())
    }
}
