package app.sada.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

class FormatTest {
    private val arabic = Locale.forLanguageTag("ar")
    private val riyadh = ZoneId.of("Asia/Riyadh")
    private val startedAt = LocalDateTime.of(2026, 11, 29, 15, 5).atZone(riyadh).toInstant().toEpochMilli()

    @Test
    fun durationUsesMinutesAndSeconds() {
        assertEquals("0:07", Format.duration(7_000))
        assertEquals("12:05", Format.duration(725_000))
        assertEquals("0:00", Format.duration(0))
    }

    @Test
    fun durationAddsHoursWhenNeeded() {
        assertEquals("1:02:03", Format.duration(3_723_000))
    }

    @Test
    fun negativeDurationIsZero() {
        assertEquals("0:00", Format.duration(-5))
    }

    private val units = Format.SizeUnits("%s KB", "%s MB", "%s GB")
    private val arabicUnits = Format.SizeUnits("%s ك.ب", "%s م.ب", "%s ج.ب")

    @Test
    fun sizePicksTheUnit() {
        assertEquals("512 KB", Format.size(512 * 1024, units))
        assertEquals("3.4 MB", Format.size(3_565_158, units))
        assertEquals("1.2 GB", Format.size(1_288_490_189, units))
    }

    @Test
    fun sizeUsesTheGivenUnitTexts() {
        assertEquals("3.4 م.ب", Format.size(3_565_158, arabicUnits))
    }

    @Test
    fun numbersStayAsciiUnderArabicDefaultLocale() = withDefaultLocale("ar-SA") {
        assertEquals("12:05", Format.duration(725_000))
        assertEquals("1:02:03", Format.duration(3_723_000))
        assertEquals("3.4 MB", Format.size(3_565_158, units))
        assertEquals("512 KB", Format.size(512 * 1024, units))
    }

    @Test
    fun ltrWrapsInDirectionalIsolate() {
        val wrapped = Format.ltr("+966551234567")
        assertTrue(wrapped.startsWith("\u2066"))
        assertTrue(wrapped.endsWith("\u2069"))
        assertEquals("\u2066+966551234567\u2069", wrapped)
    }

    @Test
    fun arabicDayHeaderUsesArabicMonthWithAsciiDigits() {
        val header = Format.day(LocalDate.of(2026, 11, 29), arabic)
        assertAsciiDigits(header)
        assertTrue(header, header.startsWith("29 "))
        assertTrue(header, header.endsWith(" 2026"))
        assertTrue(header, header.any { it in '\u0600'..'\u06FF' })
    }

    @Test
    fun englishDayHeaderIsMonthDayYear() {
        assertEquals("November 29, 2026", Format.day(LocalDate.of(2026, 11, 29), Locale.US))
    }

    @Test
    fun arabicSaudiLocaleKeepsAsciiDigitsInDayAndTime() {
        val locale = Locale.forLanguageTag("ar-SA")
        assertAsciiDigits(Format.day(LocalDate.of(2026, 11, 29), locale))
        assertAsciiDigits(Format.time(startedAt, riyadh, locale))
    }

    @Test
    fun timeUsesTwelveHourClockWithAsciiDigits() {
        val english = Format.time(startedAt, riyadh, Locale.US)
        assertTrue(english, english.startsWith("3:05") && english.endsWith("PM"))
        val arabicTime = Format.time(startedAt, riyadh, arabic)
        assertAsciiDigits(arabicTime)
        assertTrue(arabicTime, arabicTime.startsWith("3:05 "))
    }

    private fun assertAsciiDigits(text: String) {
        assertTrue(text, text.filter(Char::isDigit).all { it in '0'..'9' })
    }

    private fun withDefaultLocale(tag: String, block: () -> Unit) {
        val saved = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag(tag))
        try {
            block()
        } finally {
            Locale.setDefault(saved)
        }
    }

    @Test
    fun monthNameUsesWesternDigitsInArabic() {
        assertEquals("November 2026", Format.month(java.time.YearMonth.of(2026, 11), Locale.US))
        val name = Format.month(java.time.YearMonth.of(2026, 11), arabic)
        assertTrue(name, name.endsWith("2026"))
    }

    @Test
    fun hoursHaveOneDecimalAndAPoint() {
        assertEquals("0.0", Format.hours(0))
        assertEquals("1.5", Format.hours(5_400_000))
        assertEquals("12.3", Format.hours(44_280_000))
        assertEquals("1.5", Format.hours(5_400_000))
    }
}
