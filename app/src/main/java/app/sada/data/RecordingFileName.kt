package app.sada.data

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale

object RecordingFileName {
    private val format = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss", Locale.ROOT)
    private val strict = DateTimeFormatter.ofPattern("uuuu-MM-dd_HH-mm-ss", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT)

    // MediaStore adds " (1)" when a name is taken in the folder
    private val pattern = Regex("""Sada_([0-9]{4}-[0-9]{2}-[0-9]{2}_[0-9]{2}-[0-9]{2}-[0-9]{2})(?: \([0-9]+\))?\.m4a""")

    fun forStart(epochMs: Long, zone: ZoneId): String =
        "Sada_${format.format(Instant.ofEpochMilli(epochMs).atZone(zone))}.m4a"

    fun startOf(fileName: String, zone: ZoneId): Long? {
        val stamp = pattern.matchEntire(fileName)?.groupValues?.get(1) ?: return null
        return try {
            LocalDateTime.parse(stamp, strict).atZone(zone).toInstant().toEpochMilli()
        } catch (e: DateTimeParseException) {
            null
        }
    }
}
