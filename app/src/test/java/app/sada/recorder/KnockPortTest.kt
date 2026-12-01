package app.sada.recorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KnockPortTest {
    @Test
    fun tcpPortsAreKept() {
        assertEquals(1, KnockPort.of(1))
        assertEquals(40123, KnockPort.of(40123))
        assertEquals(65535, KnockPort.of(65535))
    }

    @Test
    fun missingOrOutOfRangeIsNoPort() {
        assertNull(KnockPort.of(0))
        assertNull(KnockPort.of(-1))
        assertNull(KnockPort.of(65536))
    }
}
