package app.sada.debug.demo

import app.sada.data.Direction
import app.sada.data.RecordingFileName
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

enum class DemoLang {
    EN, AR;

    companion object {
        fun parse(value: String?): DemoLang? = entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
    }
}

class DemoCall(
    val nameIndex: Int,
    val direction: Direction,
    val startedAt: Long,
    val durationMs: Long,
    val youShare: Double,
    val seed: Long,
) {
    val number: String get() = "0500000%03d".format(nameIndex + 1)

    fun fileName(zone: ZoneId): String = RecordingFileName.forStart(startedAt, zone)
}

object DemoPlan {
    private val en = listOf("Mom", "Ahmed", "Sara", "Dentist's office", "Office", "Omar", "Lina", "Delivery", "Dad")
    private val ar = listOf("أمي", "أحمد", "سارة", "عيادة الأسنان", "المكتب", "عمر", "لينا", "التوصيل", "أبي")

    // The seconds field is always 59, which real recordings rarely hit and the owner list double-checks
    private val markerName = Regex("Sada_\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-59\\.m4a")
    private val fakeNumber = Regex("0500000\\d{3}")

    // dayOffset 0 means "minutes before now"; otherwise minuteOfDay on that day
    private class Spec(
        val name: Int,
        val direction: Direction,
        val dayOffset: Int,
        val whenMin: Int,
        val seconds: Int,
        val youShare: Double,
    )

    private val specs = listOf(
        Spec(0, Direction.INCOMING, 0, 22, 184, 0.50),
        Spec(3, Direction.OUTGOING, 0, 75, 42, 0.22),
        Spec(1, Direction.OUTGOING, 1, 11 * 60 + 20, 348, 0.78),
        Spec(2, Direction.INCOMING, 1, 18 * 60 + 5, 141, 0.50),
        Spec(7, Direction.INCOMING, 2, 14 * 60 + 40, 27, 0.45),
        Spec(4, Direction.INCOMING, 3, 9 * 60 + 15, 360, 0.70),
        Spec(5, Direction.OUTGOING, 4, 20 * 60 + 30, 72, 0.55),
        Spec(6, Direction.OUTGOING, 6, 16 * 60 + 10, 250, 0.27),
        Spec(8, Direction.INCOMING, 8, 21 * 60, 3750, 0.50),
        Spec(0, Direction.OUTGOING, 10, 8 * 60 + 45, 125, 0.60),
    )

    fun names(lang: DemoLang): List<String> = if (lang == DemoLang.AR) ar else en

    fun calls(nowMs: Long, zone: ZoneId): List<DemoCall> {
        val today = Instant.ofEpochMilli(nowMs).atZone(zone)
        return specs.mapIndexed { index, s ->
            val at: ZonedDateTime = if (s.dayOffset == 0) {
                today.minusMinutes(s.whenMin.toLong())
            } else {
                today.toLocalDate().minusDays(s.dayOffset.toLong()).atStartOfDay(zone).plusMinutes(s.whenMin.toLong())
            }
            // One second before the minute, so the name ends in -59 and never lies in the future
            val started = at.truncatedTo(ChronoUnit.MINUTES).toInstant().toEpochMilli() - 1000
            DemoCall(s.name, s.direction, started, s.seconds * 1000L, s.youShare, seed = 100L + index)
        }
    }

    fun isDemoFileName(name: String): Boolean = markerName.matches(name)

    fun isDemoNumber(number: String?): Boolean = number != null && fakeNumber.matches(number)

    fun nameFor(number: String?, lang: DemoLang): String? =
        number?.takeIf(::isDemoNumber)?.takeLast(3)?.toInt()?.let { names(lang).getOrNull(it - 1) }

    fun owns(listedUris: Set<String>, uri: String, fileName: String, number: String?): Boolean =
        uri in listedUris && isDemoFileName(fileName) && isDemoNumber(number)
}
