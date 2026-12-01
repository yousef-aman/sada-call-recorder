package app.sada.debug.demo

import app.sada.data.Direction
import app.sada.data.RecordingFileName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class DemoPlanTest {
    private val zone = ZoneId.of("Asia/Riyadh")
    private val now = ZonedDateTime.of(2026, 12, 1, 15, 30, 12, 0, zone).toInstant().toEpochMilli()
    private val calls = DemoPlan.calls(now, zone)

    @Test
    fun aboutTenCallsWithBothDirections() {
        assertEquals(10, calls.size)
        assertTrue(calls.any { it.direction == Direction.INCOMING })
        assertTrue(calls.any { it.direction == Direction.OUTGOING })
    }

    @Test
    fun spansTodayYesterdayAndTenDays() {
        val days = calls.map { daysAgo(it.startedAt) }.toSet()
        assertTrue(0 in days)
        assertTrue(1 in days)
        assertEquals(10, days.max())
        assertTrue(calls.all { it.startedAt <= now })
    }

    @Test
    fun filesCarryTheSecondsMarker() {
        for (call in calls) {
            val name = RecordingFileName.forStart(call.startedAt, zone)
            assertTrue(name, name.endsWith("-59.m4a"))
            assertTrue(DemoPlan.isDemoFileName(name))
            assertEquals(name, call.fileName(zone))
        }
        assertEquals(calls.size, calls.map { it.fileName(zone) }.toSet().size)
    }

    @Test
    fun realRecordingNamesAreNotDemoNames() {
        assertFalse(DemoPlan.isDemoFileName("Sada_2026-12-01_15-30-12.m4a"))
        assertFalse(DemoPlan.isDemoFileName("Sada_2026-12-01_15-30-59.mp3"))
        assertFalse(DemoPlan.isDemoFileName("other.m4a"))
    }

    @Test
    fun numbersAreObviouslyFake() {
        for (call in calls) {
            assertTrue(call.number, Regex("0500000\\d{3}").matches(call.number))
            assertTrue(DemoPlan.isDemoNumber(call.number))
        }
        assertFalse(DemoPlan.isDemoNumber("0501234567"))
        assertFalse(DemoPlan.isDemoNumber(null))
    }

    @Test
    fun durationsRunFromTwentySecondsToOverAnHour() {
        assertTrue(calls.all { it.durationMs >= 20_000 })
        assertTrue(calls.count { it.durationMs >= 60 * 60_000L } == 1)
        assertTrue(calls.filter { it.durationMs < 60 * 60_000L }.all { it.durationMs <= 6 * 60_000L })
        assertTrue(calls.any { it.durationMs <= 30_000 })
    }

    @Test
    fun namesComeInBothLanguages() {
        assertEquals(listOf("Mom", "Ahmed", "Sara", "Dentist's office", "Office", "Omar", "Lina", "Delivery", "Dad"), DemoPlan.names(DemoLang.EN))
        assertEquals(listOf("أمي", "أحمد", "سارة", "عيادة الأسنان", "المكتب", "عمر", "لينا", "التوصيل", "أبي"), DemoPlan.names(DemoLang.AR))
        assertEquals(9, calls.map { it.nameIndex }.toSet().size)
    }

    @Test
    fun parsesLanguage() {
        assertEquals(DemoLang.EN, DemoLang.parse("en"))
        assertEquals(DemoLang.AR, DemoLang.parse("AR"))
        assertNull(DemoLang.parse("fr"))
        assertNull(DemoLang.parse(null))
    }

    @Test
    fun ownershipNeedsListedUriAndBothMarkers() {
        val uri = "content://media/external/audio/media/42"
        val name = "Sada_2026-12-01_10-00-59.m4a"
        assertTrue(DemoPlan.owns(setOf(uri), uri, name, "0500000003"))
        assertFalse(DemoPlan.owns(emptySet(), uri, name, "0500000003"))
        assertFalse(DemoPlan.owns(setOf(uri), uri, "Sada_2026-12-01_10-00-12.m4a", "0500000003"))
        assertFalse(DemoPlan.owns(setOf(uri), uri, name, "0551234567"))
        assertFalse(DemoPlan.owns(setOf(uri), "content://media/external/audio/media/43", name, "0500000003"))
    }

    @Test
    fun relabelMapsEachFakeNumberToItsName() {
        for (call in calls) {
            assertEquals(DemoPlan.names(DemoLang.AR)[call.nameIndex], DemoPlan.nameFor(call.number, DemoLang.AR))
            assertEquals(DemoPlan.names(DemoLang.EN)[call.nameIndex], DemoPlan.nameFor(call.number, DemoLang.EN))
        }
        assertNull(DemoPlan.nameFor("0551234567", DemoLang.AR))
        assertNull(DemoPlan.nameFor(null, DemoLang.AR))
        assertNull(DemoPlan.nameFor("0500000099", DemoLang.AR))
    }

    private fun daysAgo(epoch: Long): Int {
        val d = Instant.ofEpochMilli(epoch).atZone(zone).toLocalDate()
        return java.time.temporal.ChronoUnit.DAYS.between(d, Instant.ofEpochMilli(now).atZone(zone).toLocalDate()).toInt()
    }
}
