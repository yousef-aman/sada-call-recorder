package app.sada.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.ZoneId
import java.util.Locale

class RecordingFileNameTest {
    private lateinit var savedLocale: Locale

    @Before
    fun arabicDefaultLocale() {
        savedLocale = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("ar-SA"))
    }

    @After
    fun restoreLocale() {
        Locale.setDefault(savedLocale)
    }

    @Test
    fun nameUsesStartTimeInZoneWithAsciiDigits() {
        // 2026-11-29T17:37:05 Riyadh time
        val name = RecordingFileName.forStart(1_795_963_025_000L, ZoneId.of("Asia/Riyadh"))

        assertEquals("Sada_2026-11-29_17-37-05.m4a", name)
        assertTrue(name.all { it.code < 128 })
    }

    @Test
    fun startIsReadBackFromTheNameInZone() {
        assertEquals(1_795_963_025_000L, RecordingFileName.startOf("Sada_2026-11-29_17-37-05.m4a", ZoneId.of("Asia/Riyadh")))
    }

    @Test
    fun nameAndStartRoundTrip() {
        val zone = ZoneId.of("Europe/Berlin")
        for (start in listOf(1_795_963_025_000L, 1_700_000_000_000L, 1_767_225_599_000L)) {
            assertEquals(start, RecordingFileName.startOf(RecordingFileName.forStart(start, zone), zone))
        }
    }

    @Test
    fun mediaStoreDuplicateSuffixIsAccepted() {
        assertEquals(1_795_963_025_000L, RecordingFileName.startOf("Sada_2026-11-29_17-37-05 (1).m4a", ZoneId.of("Asia/Riyadh")))
    }

    @Test
    fun namesSadaDidNotWriteAreRejected() {
        val zone = ZoneId.of("Asia/Riyadh")
        val names = listOf(
            "Sada_2026-11-29_17-37-05.mp3",
            "Sada_2026-11-29_17-37-05.m4a.bak",
            "sada_2026-11-29_17-37-05.m4a",
            "Call_2026-11-29_17-37-05.m4a",
            "Sada_2026-11-29_17-37.m4a",
            "Sada_2026-11-29 17-37-05.m4a",
            "Sada_2026-11-29_17-37-05(1).m4a",
            "Sada_٢٠٢٦-١١-٢٩_١٧-٣٧-٠٥.m4a",
            "",
        )
        for (name in names) assertNull(name, RecordingFileName.startOf(name, zone))
    }

    @Test
    fun impossibleDatesAndTimesAreRejected() {
        val zone = ZoneId.of("Asia/Riyadh")
        for (name in listOf(
            "Sada_2026-02-30_10-00-00.m4a",
            "Sada_2026-13-01_10-00-00.m4a",
            "Sada_2026-11-29_24-00-00.m4a",
            "Sada_2026-11-29_10-60-00.m4a",
        )) {
            assertNull(name, RecordingFileName.startOf(name, zone))
        }
    }
}
