package app.sada.recorder

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineCallGateTest {
    @Test
    fun shellSendingABinderIsAccepted() {
        assertTrue(EngineCallGate.accepts(2000, "sendBinder", true))
    }

    @Test
    fun anyOtherCallerIsRejected() {
        for (uid in listOf(10123, 10490, 0, 1000)) {
            assertFalse("$uid", EngineCallGate.accepts(uid, "sendBinder", true))
        }
    }

    @Test
    fun otherMethodsOrAMissingBinderAreRejected() {
        assertFalse(EngineCallGate.accepts(2000, "query", true))
        assertFalse(EngineCallGate.accepts(2000, "sendBinder", false))
    }
}
