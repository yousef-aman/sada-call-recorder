package app.sada.ui.settings

import java.util.Locale
import kotlin.math.roundToLong

object StorageHours {
    // AAC at 64 kbps stereo
    const val BYTES_PER_SECOND = 8_000L

    private const val SECONDS_PER_HOUR = 3600.0
    private const val ONE_DECIMAL_BELOW = 9.95
    private const val TENS_BELOW = 995.0

    fun hours(bytes: Long): Double = bytes.coerceAtLeast(0) / (BYTES_PER_SECOND * SECONDS_PER_HOUR)

    fun format(bytes: Long): String {
        val hours = hours(bytes)
        if (hours < ONE_DECIMAL_BELOW) return String.format(Locale.US, "%.1f", hours)
        val step = if (hours < TENS_BELOW) 10 else 100
        val rounded = (hours / step).roundToLong() * step
        return String.format(Locale.US, "%,d", rounded)
    }
}
