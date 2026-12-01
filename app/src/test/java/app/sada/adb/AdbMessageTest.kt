package app.sada.adb

import app.sada.adb.AdbProtocol.A_CNXN
import app.sada.adb.AdbProtocol.A_MAXDATA
import app.sada.adb.AdbProtocol.A_OKAY
import app.sada.adb.AdbProtocol.A_VERSION
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.DataInputStream

class AdbMessageTest {

    private val cnxnBytes = byteArrayOf(
        0x43, 0x4E, 0x58, 0x4E, // CNXN
        0x00, 0x00, 0x00, 0x01, // A_VERSION
        0x00, 0x10, 0x00, 0x00, // A_MAXDATA = 4096
        0x07, 0x00, 0x00, 0x00, // data_length
        0x32, 0x02, 0x00, 0x00, // byte sum of "host::\0" = 562
        0xBC.toByte(), 0xB1.toByte(), 0xA7.toByte(), 0xB1.toByte(), // magic = command xor 0xFFFFFFFF
        0x68, 0x6F, 0x73, 0x74, 0x3A, 0x3A, 0x00, // "host::\0"
    )

    private fun read(bytes: ByteArray) = AdbMessage.read(DataInputStream(ByteArrayInputStream(bytes)))

    @Test
    fun `CNXN encodes to the known bytes`() {
        val message = AdbMessage(A_CNXN, A_VERSION, A_MAXDATA, "host::")

        assertEquals(7, message.data_length)
        assertEquals(562, message.data_crc32)
        assertEquals(A_CNXN.inv(), message.magic)
        assertArrayEquals(cnxnBytes, message.toByteArray())
    }

    @Test
    fun `CNXN bytes decode back to the same message`() {
        val decoded = read(cnxnBytes)

        assertEquals(AdbMessage(A_CNXN, A_VERSION, A_MAXDATA, "host::"), decoded)
        assertArrayEquals("host::\u0000".toByteArray(), decoded.data)
    }

    @Test
    fun `message without data has zero length and checksum`() {
        val message = AdbMessage(A_OKAY, 1, 2, null as ByteArray?)

        assertEquals(0, message.data_length)
        assertEquals(0, message.data_crc32)
        assertNull(message.data)
        assertEquals(24, message.toByteArray().size)
        assertTrue(message.validate())
    }

    @Test
    fun `checksum counts bytes as unsigned`() {
        val message = AdbMessage(A_OKAY, 0, 0, byteArrayOf(0xFF.toByte(), 0x01))

        assertEquals(256, message.data_crc32)
    }

    @Test
    fun `wrong magic is rejected`() {
        val bytes = cnxnBytes.copyOf().also { it[20] = 0 }

        assertThrows(IllegalArgumentException::class.java) { read(bytes) }
    }

    @Test
    fun `wrong checksum is rejected`() {
        val bytes = cnxnBytes.copyOf().also { it[16] = 0x33 }

        assertThrows(IllegalArgumentException::class.java) { read(bytes) }
    }

    @Test
    fun `tampered data is rejected`() {
        val bytes = cnxnBytes.copyOf().also { it[24] = 0x48 }

        assertFalse(AdbMessage(A_CNXN, A_VERSION, A_MAXDATA, 7, 562, A_CNXN.inv(), bytes.copyOfRange(24, 31)).validate())
        assertThrows(IllegalArgumentException::class.java) { read(bytes) }
    }
}
