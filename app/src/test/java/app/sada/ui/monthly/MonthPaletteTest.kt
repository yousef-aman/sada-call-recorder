package app.sada.ui.monthly

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import app.sada.ui.theme.BrandTeal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class MonthPaletteTest {
    private fun contrast(a: Color, b: Color): Float {
        val la = a.luminance()
        val lb = b.luminance()
        return (max(la, lb) + 0.05f) / (min(la, lb) + 0.05f)
    }

    private fun assertReadable(what: String, text: Color, background: Color) {
        val ratio = contrast(text.compositeOver(background), background)
        assertTrue("$what: $ratio", ratio >= 4.5f)
    }

    @Test
    fun theGradientStartsFromTheBrandTeal() = assertEquals(BrandTeal, MonthPalette.gradient.first())

    @Test
    fun whiteTextIsReadableEverywhereOnTheCard() {
        for (stop in MonthPalette.gradient) {
            val tile = Color.White.copy(alpha = MonthPalette.TILE_ALPHA).compositeOver(stop)
            assertReadable("title on $stop", Color.White, stop)
            assertReadable("footer on $stop", Color.White.copy(alpha = MonthPalette.FOOTER_ALPHA), stop)
            assertReadable("tile value on $stop", Color.White, tile)
            assertReadable("tile note on $stop", Color.White.copy(alpha = MonthPalette.NOTE_ALPHA), tile)
        }
    }
}
