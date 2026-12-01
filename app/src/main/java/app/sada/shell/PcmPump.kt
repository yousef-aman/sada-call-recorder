package app.sada.shell

import java.io.IOException
import java.io.InputStream

interface PcmSink {
    fun write(pcm: ShortArray, length: Int, ptsUs: Long)
    fun finish(): Boolean
}

data class PumpResult(val samples: Int, val durationUs: Long)

object PcmPump {
    fun pump(input: InputStream, leveler: ChannelLeveler, sink: PcmSink): PumpResult {
        var buffer = ShortArray(0)
        var firstPtsUs = 0L
        var lastPtsUs = 0L
        var written = 0
        while (true) {
            // Closing the socket surfaces as an exception, the normal way to stop the pump
            val packet = try {
                ScrcpyStream.readPacket(input)
            } catch (e: IOException) {
                null
            } ?: break
            val bytes = packet.payload
            if (packet.isConfig || bytes.isEmpty() || bytes.size % FRAME_BYTES != 0) continue
            val length = bytes.size / 2
            if (buffer.size < length) buffer = ShortArray(length)
            for (i in 0 until length) {
                buffer[i] = ((bytes[2 * i].toInt() and 0xff) or (bytes[2 * i + 1].toInt() shl 8)).toShort()
            }
            leveler.process(buffer, length)
            if (written == 0) firstPtsUs = packet.ptsUs
            var ptsUs = packet.ptsUs - firstPtsUs
            if (written > 0 && ptsUs <= lastPtsUs) ptsUs = lastPtsUs + 1
            // An encoder failure stops the pump but what was written stays, so return its duration instead of losing it
            try {
                sink.write(buffer, length, ptsUs)
            } catch (e: Exception) {
                break
            }
            lastPtsUs = ptsUs
            written++
        }
        return PumpResult(written, lastPtsUs)
    }

    private const val FRAME_BYTES = 4
}
