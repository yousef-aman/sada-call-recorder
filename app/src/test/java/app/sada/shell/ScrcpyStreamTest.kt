package app.sada.shell

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrcpyStreamTest {
    @Test
    fun aacCodecIdIsUnknownNowThatOnlyRawIsRequested() {
        assertEquals(ScrcpyStream.Header.Unknown(0x00616163), ScrcpyStream.readHeader(stream(0x00, 0x61, 0x61, 0x63)))
    }

    @Test
    fun rawCodecIdIsRaw() {
        assertEquals(ScrcpyStream.Header.Raw, ScrcpyStream.readHeader(stream(0x00, 0x72, 0x61, 0x77)))
    }

    @Test
    fun zeroCodecIdIsDisabled() {
        assertEquals(ScrcpyStream.Header.Disabled, ScrcpyStream.readHeader(stream(0x00, 0x00, 0x00, 0x00)))
    }

    @Test
    fun oneCodecIdIsConfigError() {
        assertEquals(ScrcpyStream.Header.ConfigError, ScrcpyStream.readHeader(stream(0x00, 0x00, 0x00, 0x01)))
    }

    @Test
    fun otherCodecIdIsUnknown() {
        assertEquals(
            ScrcpyStream.Header.Unknown(0x6f707573),
            ScrcpyStream.readHeader(stream(0x6f, 0x70, 0x75, 0x73)),
        )
    }

    @Test
    fun shortHeaderThrowsEof() {
        assertThrows(EOFException::class.java) {
            ScrcpyStream.readHeader(stream(0x00, 0x61, 0x61))
        }
    }

    @Test
    fun configPacketIsParsed() {
        val packet = ScrcpyStream.readPacket(
            stream(
                0x40, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
                0x00, 0x00, 0x00, 0x02,
                0x11, 0x90,
            ),
        )

        assertNotNull(packet)
        assertTrue(packet!!.isConfig)
        assertEquals(0L, packet.ptsUs)
        assertArrayEquals(byteArrayOf(0x11, 0x90.toByte()), packet.payload)
    }

    @Test
    fun videoBitIsMaskedOutOfTimestamp() {
        val bytes = packetBytes(110032755243L or (1L shl 63), byteArrayOf(1))

        val packet = ScrcpyStream.readPacket(ByteArrayInputStream(bytes))

        assertNotNull(packet)
        assertEquals(110032755243L, packet!!.ptsUs)
        assertFalse(packet.isConfig)
    }

    @Test
    fun keyFrameBitIsMaskedOutOfTimestamp() {
        val bytes = packetBytes(110032755243L or (1L shl 61), byteArrayOf(1, 2, 3))

        val packet = ScrcpyStream.readPacket(ByteArrayInputStream(bytes))

        assertNotNull(packet)
        assertEquals(110032755243L, packet!!.ptsUs)
        assertFalse(packet.isConfig)
        assertArrayEquals(byteArrayOf(1, 2, 3), packet.payload)
    }

    @Test
    fun truncatedPacketHeaderGivesNull() {
        assertNull(ScrcpyStream.readPacket(stream(0x00, 0x00, 0x00, 0x19, 0x9e, 0x76, 0x9a)))
    }

    @Test
    fun truncatedPayloadGivesNull() {
        val bytes = packetBytes(110032755243L, byteArrayOf(1, 2, 3, 4)).copyOf(12 + 2)

        assertNull(ScrcpyStream.readPacket(ByteArrayInputStream(bytes)))
    }

    @Test
    fun oversizedPacketThrows() {
        assertThrows(IOException::class.java) {
            ScrcpyStream.readPacket(
                stream(
                    0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
                    0x00, 0x20, 0x00, 0x00,
                ),
            )
        }
    }

    @Test
    fun negativeSizeThrows() {
        assertThrows(IOException::class.java) {
            ScrcpyStream.readPacket(
                stream(
                    0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
                    0xff, 0xff, 0xff, 0xff,
                ),
            )
        }
    }

    @Test
    fun sizeJustOverLimitThrows() {
        val bytes = packetBytes(0L, ByteArray(0), size = ScrcpyStream.MAX_PACKET_BYTES + 1)

        assertThrows(IOException::class.java) {
            ScrcpyStream.readPacket(ByteArrayInputStream(bytes))
        }
    }

    @Test
    fun sizeAtLimitIsAccepted() {
        val bytes = packetBytes(110032755243L, ByteArray(ScrcpyStream.MAX_PACKET_BYTES))

        val packet = ScrcpyStream.readPacket(ByteArrayInputStream(bytes))

        assertNotNull(packet)
        assertEquals(ScrcpyStream.MAX_PACKET_BYTES, packet!!.payload.size)
    }

    private fun stream(vararg bytes: Int) = ByteArrayInputStream(ByteArray(bytes.size) { bytes[it].toByte() })

    private fun packetBytes(ptsAndFlags: Long, payload: ByteArray, size: Int = payload.size): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).apply {
            writeLong(ptsAndFlags)
            writeInt(size)
            write(payload)
        }
        return out.toByteArray()
    }
}
