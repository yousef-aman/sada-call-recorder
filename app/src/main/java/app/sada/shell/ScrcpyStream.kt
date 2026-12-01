package app.sada.shell

import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream

object ScrcpyStream {
    sealed interface Header {
        data object Raw : Header
        data object Disabled : Header
        data object ConfigError : Header
        data class Unknown(val id: Int) : Header
    }

    class Packet(val ptsUs: Long, val isConfig: Boolean, val payload: ByteArray)

    const val MAX_PACKET_BYTES = 1 shl 20

    private const val RAW_CODEC_ID = 0x00726177
    private const val CONFIG_FLAG = 1L shl 62
    // Bit 61 is the key-frame flag, meaningless for raw audio, so it is masked off with the bits above it
    private const val PTS_MASK = (1L shl 61) - 1

    fun readHeader(input: InputStream): Header = when (val id = DataInputStream(input).readInt()) {
        RAW_CODEC_ID -> Header.Raw
        0 -> Header.Disabled
        1 -> Header.ConfigError
        else -> Header.Unknown(id)
    }

    fun readPacket(input: InputStream): Packet? {
        val data = DataInputStream(input)
        return try {
            val ptsAndFlags = data.readLong()
            val size = data.readInt()
            if (size !in 0..MAX_PACKET_BYTES) throw IOException("Invalid packet size: $size")
            val payload = ByteArray(size)
            data.readFully(payload)
            Packet(
                ptsUs = ptsAndFlags and PTS_MASK,
                isConfig = (ptsAndFlags and CONFIG_FLAG) != 0L,
                payload = payload,
            )
        } catch (e: EOFException) {
            null
        }
    }
}
