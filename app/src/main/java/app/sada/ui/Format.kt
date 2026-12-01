package app.sada.ui

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object Format {
    private const val KB = 1024.0
    private const val MB = KB * 1024
    private const val GB = MB * 1024

    private val formatters = ConcurrentHashMap<Pair<String, Locale>, DateTimeFormatter>()

    // Latin digits in every locale
    private fun formatter(pattern: String, locale: Locale): DateTimeFormatter =
        formatters.getOrPut(pattern to locale) {
            DateTimeFormatter.ofPattern(pattern, locale).withDecimalStyle(DecimalStyle.STANDARD)
        }

    fun duration(ms: Long): String {
        val totalSeconds = ms.coerceAtLeast(0) / 1000
        val hours = totalSeconds / 3600
        val minutes = totalSeconds % 3600 / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    // Each unit is a template with one %s for the number
    class SizeUnits(val kb: String, val mb: String, val gb: String)

    fun size(bytes: Long, units: SizeUnits): String {
        val value = bytes.coerceAtLeast(0).toDouble()
        return when {
            value < MB -> units.kb.format(String.format(Locale.US, "%.0f", value / KB))
            value < GB -> units.mb.format(String.format(Locale.US, "%.1f", value / MB))
            else -> units.gb.format(String.format(Locale.US, "%.1f", value / GB))
        }
    }

    fun hours(ms: Long): String =
        String.format(Locale.US, "%.1f", ms.coerceAtLeast(0) / 3_600_000.0)

    fun month(month: YearMonth, locale: Locale): String = formatter("MMMM yyyy", locale).format(month)

    fun ltr(text: String): String = "\u2066$text\u2069"

    fun day(date: LocalDate, locale: Locale): String =
        formatter(if (locale.language == "ar") "d MMMM yyyy" else "MMMM d, yyyy", locale).format(date)

    fun time(epochMs: Long, zone: ZoneId, locale: Locale): String =
        formatter("h:mm a", locale).format(Instant.ofEpochMilli(epochMs).atZone(zone))
}
