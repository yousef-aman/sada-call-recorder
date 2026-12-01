package app.sada.ui.list

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EchoRingsTest {
    @Test
    fun ringsAreInvisibleBeforeTheyStartAndAfterTheyEnd() {
        assertEquals(0f, EchoRings.alpha(0f, 0), 0f)
        assertEquals(0f, EchoRings.alpha(1f, 0), 1e-6f)
        assertEquals(0f, EchoRings.alpha(1f, EchoRings.COUNT - 1), 1e-6f)
    }

    @Test
    fun laterRingsStartLater() {
        assertEquals(0f, EchoRings.alpha(0.05f, EchoRings.COUNT - 1), 0f)
        assertTrue(EchoRings.alpha(0.2f, 0) > 0f)
    }

    @Test
    fun radiusGrowsFromZeroToOneAndNeverShrinks() {
        assertEquals(0f, EchoRings.radius(0f, 0), 0f)
        var last = 0f
        for (step in 0..20) {
            val r = EchoRings.radius(step / 20f, 1)
            assertTrue(r >= last)
            assertTrue(r in 0f..1f)
            last = r
        }
        assertEquals(1f, EchoRings.radius(1f, 0), 1e-6f)
    }

    @Test
    fun alphaStaysSubtle() {
        for (index in 0 until EchoRings.COUNT) for (step in 0..20) {
            assertTrue(EchoRings.alpha(step / 20f, index) <= EchoRings.MAX_ALPHA)
        }
    }
}
