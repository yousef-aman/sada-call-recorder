package app.sada.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PairingCodeTest {

    @Test
    fun `Arabic-Indic digits become ASCII`() {
        assertEquals("123456", PairingCode.normalize("١٢٣٤٥٦"))
    }

    @Test
    fun `Persian digits become ASCII`() {
        assertEquals("123456", PairingCode.normalize("۱۲۳۴۵۶"))
    }

    @Test
    fun `whitespace is dropped`() {
        assertEquals("123456", PairingCode.normalize(" 123 456 "))
    }

    @Test
    fun `five digits are rejected`() {
        assertNull(PairingCode.normalize("12345"))
    }

    @Test
    fun `seven digits are rejected`() {
        assertNull(PairingCode.normalize("1234567"))
    }

    @Test
    fun `letters are rejected`() {
        assertNull(PairingCode.normalize("abcdef"))
    }

    @Test
    fun `a letter among digits is rejected`() {
        assertNull(PairingCode.normalize("12a456"))
    }

    @Test
    fun `empty input is rejected`() {
        assertNull(PairingCode.normalize(""))
    }
}
