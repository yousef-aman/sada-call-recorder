package app.sada.ui.list

import app.sada.data.Recording
import app.sada.data.Status
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchNormalizerTest {
    @Test
    fun normalizeConvertsArabicIndicDigitsAndStripsSeparators() {
        assertEquals("0551234567", SearchNormalizer.normalize("٠٥٥ ١٢٣-٤٥٦٧"))
    }

    @Test
    fun normalizeConvertsPersianDigits() {
        assertEquals("0551", SearchNormalizer.normalize("۰۵۵۱"))
    }

    @Test
    fun normalizeStripsPlusAndParentheses() {
        assertEquals("96655123", SearchNormalizer.normalize("+966 (55) 123"))
    }

    @Test
    fun normalizeTrimsAndLowercases() {
        assertEquals("ahmed", SearchNormalizer.normalize("  Ahmed "))
    }

    @Test
    fun normalizeFoldsAlefForms() {
        assertEquals("اااا", SearchNormalizer.normalize("أإآٱ"))
    }

    @Test
    fun normalizeFoldsTaMarbutaAndAlefMaqsura() {
        assertEquals("فاطمه", SearchNormalizer.normalize("فاطمة"))
        assertEquals("علي", SearchNormalizer.normalize("على"))
    }

    @Test
    fun normalizeStripsTashkeelAndTatweel() {
        assertEquals("محمد", SearchNormalizer.normalize("مُحَمَّد"))
        assertEquals("محمد", SearchNormalizer.normalize("مـحـمـد"))
        assertEquals("الرحمن", SearchNormalizer.normalize("الرحمٰن"))
        assertEquals("", SearchNormalizer.normalize("\u064B\u064C\u064D\u064E\u064F\u0650\u0651\u0652\u0670\u0640"))
    }

    @Test
    fun arabicSpellingVariantsMatchEachOther() {
        assertTrue(SearchNormalizer.matches(recording(name = "أحمد"), "احمد"))
        assertTrue(SearchNormalizer.matches(recording(name = "فاطمة"), "فاطمه"))
        assertTrue(SearchNormalizer.matches(recording(name = "محمد"), "مُحَمَّد"))
        assertTrue(SearchNormalizer.matches(recording(name = "مُحَمَّد"), "محمد"))
        assertTrue(SearchNormalizer.matches(recording(name = "على"), "علي"))
        assertTrue(SearchNormalizer.matches(recording(name = "علي"), "على"))
    }

    @Test
    fun emptyQueryMatchesEverything() {
        assertTrue(SearchNormalizer.matches(recording(), ""))
        assertTrue(SearchNormalizer.matches(recording(name = "أحمد"), "  "))
    }

    @Test
    fun matchesPartOfContactName() {
        assertTrue(SearchNormalizer.matches(recording(name = "أحمد العتيبي"), "العتيبي"))
    }

    @Test
    fun matchesNumberInLocalAndInternationalForms() {
        val saudi = recording(number = "+966551234567")

        assertTrue(SearchNormalizer.matches(saudi, "0551"))
        assertTrue(SearchNormalizer.matches(saudi, "٠٥٥١"))
        assertTrue(SearchNormalizer.matches(saudi, "55123"))
        assertTrue(SearchNormalizer.matches(saudi, "+966 55"))
    }

    @Test
    fun differentNumberDoesNotMatch() {
        assertFalse(SearchNormalizer.matches(recording(number = "+966551234567"), "0999"))
    }

    @Test
    fun recordingWithoutNameOrNumberMatchesOnlyEmptyQuery() {
        assertFalse(SearchNormalizer.matches(recording(), "055"))
    }

    private fun recording(name: String? = null, number: String? = null) = Recording(
        id = 1,
        mediaUri = "content://media/external/audio/media/1",
        fileName = "Sada_1.m4a",
        startedAt = 0,
        number = number,
        contactName = name,
        status = Status.DONE,
    )
}
