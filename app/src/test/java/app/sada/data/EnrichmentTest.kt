package app.sada.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EnrichmentTest {
    private val recording = Recording(
        id = 7,
        mediaUri = "content://media/external_primary/audio/media/42",
        fileName = "Sada_2026-11-29_17-37-05.m4a",
        startedAt = 1_795_963_025_000L,
    )

    private fun entry(number: String?, cachedName: String?, type: Int = 2) =
        CallLogEntry(number, cachedName, type, recording.startedAt - 5_000, 30)

    @Test
    fun entryNumberNameAndDirectionAreTaken() {
        val enriched = recording.enrichedWith(entry("0551234567", "أحمد"), "0500000000", "اسم آخر")

        assertEquals("0551234567", enriched.number)
        assertEquals("أحمد", enriched.contactName)
        assertEquals(Direction.OUTGOING, enriched.direction)
        assertEquals(recording.id, enriched.id)
        assertEquals(recording.mediaUri, enriched.mediaUri)
    }

    @Test
    fun emptyCachedNameFallsBackToLookedUpName() {
        val enriched = recording.enrichedWith(entry("0551234567", ""), null, "سارة")

        assertEquals("سارة", enriched.contactName)
    }

    @Test
    fun blankCachedNameFallsBackToLookedUpName() {
        val enriched = recording.enrichedWith(entry("0551234567", "   "), null, "سارة")

        assertEquals("سارة", enriched.contactName)
    }

    @Test
    fun withoutEntryFallbackNumberIsUsedAndDirectionIsUnknown() {
        val enriched = recording.enrichedWith(null, "0551234567", null)

        assertEquals("0551234567", enriched.number)
        assertEquals(Direction.UNKNOWN, enriched.direction)
    }

    @Test
    fun withoutEntryOrNumberNumberStaysNull() {
        val enriched = recording.enrichedWith(null, null, null)

        assertNull(enriched.number)
        assertNull(enriched.contactName)
        assertEquals(Direction.UNKNOWN, enriched.direction)
    }

    @Test
    fun blankEntryNumberFallsBackToFallbackNumber() {
        val enriched = recording.enrichedWith(entry("", "أحمد", type = 1), "0551234567", null)

        assertEquals("0551234567", enriched.number)
        assertEquals(Direction.INCOMING, enriched.direction)
    }
}
