package app.sada.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppLanguageTest {
    @Test
    fun followsThePhoneWhenNothingIsChosen() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.selected(null))
    }

    @Test
    fun recognisesTheSupportedLanguages() {
        assertEquals("en", AppLanguage.selected("en"))
        assertEquals("ar", AppLanguage.selected("ar"))
    }

    @Test
    fun anUnsupportedLanguageCountsAsThePhones() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.selected("fr"))
    }

    @Test
    fun namesEachLanguageInItsOwnScript() {
        assertEquals("English", AppLanguage.nativeName("en"))
        assertEquals("العربية", AppLanguage.nativeName("ar"))
        assertNull(AppLanguage.nativeName(AppLanguage.SYSTEM))
    }
}
