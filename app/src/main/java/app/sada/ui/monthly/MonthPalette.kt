package app.sada.ui.monthly

import androidx.compose.ui.graphics.Color
import app.sada.ui.theme.BrandTeal

// Fixed rather than taken from the wallpaper, so white text keeps 4.5:1 or more on every phone and in both themes
object MonthPalette {
    val gradient = listOf(BrandTeal, Color(0xFF124A66), Color(0xFF082733))
    const val TILE_ALPHA = 0.16f
    const val NOTE_ALPHA = 0.85f
    const val FOOTER_ALPHA = 0.85f
}
