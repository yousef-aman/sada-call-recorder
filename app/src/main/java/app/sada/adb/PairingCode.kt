package app.sada.adb

object PairingCode {
    const val LENGTH = 6

    // The Arabic keyboard types ١٢٣ while Settings shows 123, so both are accepted
    fun normalize(input: CharSequence): String? {
        val digits = StringBuilder(LENGTH)
        for (c in input) {
            if (c.isWhitespace()) continue
            val digit = Character.digit(c, 10)
            if (digit < 0) return null
            digits.append(digit)
        }
        return if (digits.length == LENGTH) digits.toString() else null
    }
}
