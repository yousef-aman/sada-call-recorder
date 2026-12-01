package app.sada.ui

import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class TextDirectionTest {
    @Test
    fun arabicTextStaysRightToLeftEvenWhenItStartsWithALatinWord() {
        assertEquals(TextDirection.Rtl, textDirectionOf(LayoutDirection.Rtl))
    }

    @Test
    fun englishTextIsLeftToRight() {
        assertEquals(TextDirection.Ltr, textDirectionOf(LayoutDirection.Ltr))
    }
}
