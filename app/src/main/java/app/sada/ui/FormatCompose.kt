package app.sada.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import app.sada.R
import java.util.Locale

@Composable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

@Composable
fun sizeUnits(): Format.SizeUnits {
    val kb = stringResource(R.string.size_kb)
    val mb = stringResource(R.string.size_mb)
    val gb = stringResource(R.string.size_gb)
    return remember(kb, mb, gb) { Format.SizeUnits(kb, mb, gb) }
}

@Composable
fun layoutTextDirection(): TextDirection = textDirectionOf(LocalLayoutDirection.current)

// TextDirection.Content would turn Arabic that starts with "Wireless debugging" left-to-right
fun textDirectionOf(layout: LayoutDirection): TextDirection =
    if (layout == LayoutDirection.Rtl) TextDirection.Rtl else TextDirection.Ltr
