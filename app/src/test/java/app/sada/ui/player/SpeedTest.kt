package app.sada.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class SpeedTest {
    @Test
    fun cyclesThroughOneOneAndHalfAndTwo() {
        assertEquals(1.5f, Speeds.next(1f))
        assertEquals(2f, Speeds.next(1.5f))
        assertEquals(1f, Speeds.next(2f))
    }

    @Test
    fun unknownSpeedFallsBackToNormal() {
        assertEquals(1f, Speeds.next(0.3f))
    }

    @Test
    fun labelDropsTrailingZeroAndStaysAscii() {
        val saved = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("ar-SA"))
        try {
            assertEquals("1", Speeds.label(1f))
            assertEquals("1.5", Speeds.label(1.5f))
            assertEquals("2", Speeds.label(2f))
        } finally {
            Locale.setDefault(saved)
        }
    }
}
